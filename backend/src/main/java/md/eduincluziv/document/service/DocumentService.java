package md.eduincluziv.document.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.access.DocumentAccess;
import md.eduincluziv.document.domain.DocumentCategory;
import md.eduincluziv.document.domain.DocumentStatus;
import md.eduincluziv.document.dto.DocumentDownload;
import md.eduincluziv.document.dto.DocumentMetadataResponse;
import md.eduincluziv.document.entity.DocumentRecord;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.document.repository.DocumentRepository;
import md.eduincluziv.document.validator.DocumentUploadContext;
import md.eduincluziv.document.validator.DocumentValidationChain;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentAccessPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentService {
    private static final Logger LOGGER = LoggerFactory.getLogger(DocumentService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private final DocumentRepository documents;
    private final StudentRepository students;
    private final StudentAccessPolicy accessPolicy;
    private final DocumentValidationChain validation;
    private final DocumentStorage storage;
    private final DocumentAccess protectedAccess;
    private final AuditRecorder audit;
    private final Clock clock;

    public DocumentService(DocumentRepository documents, StudentRepository students, StudentAccessPolicy accessPolicy,
                           DocumentValidationChain validation, DocumentStorage storage, DocumentAccess protectedAccess,
                           AuditRecorder audit, Clock clock) {
        this.documents = documents;
        this.students = students;
        this.accessPolicy = accessPolicy;
        this.validation = validation;
        this.storage = storage;
        this.protectedAccess = protectedAccess;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public DocumentMetadataResponse upload(AuthenticatedUser actor, UUID studentId, DocumentCategory category,
                                           MultipartFile file) {
        accessPolicy.requireProfessional(actor);
        DocumentUploadContext context = new DocumentUploadContext(actor, studentId, category, file);
        validation.validate(context);
        if (students.findByIdAndArchivedAtIsNull(studentId).isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "The requested student was not found.");
        }
        String key = UUID.randomUUID().toString();
        try {
            storage.store(key, new ByteArrayInputStream(context.bytes()));
        } catch (IOException | RuntimeException exception) {
            throw storageFailure();
        }
        registerRollbackCleanup(key);
        try {
            DocumentRecord saved = documents.saveAndFlush(new DocumentRecord(key, context.safeFilename(),
                    context.mediaType(), context.bytes().length, category, studentId, actor.id(),
                    sha256(context.bytes()), clock.instant()));
            audit.record(actor.id(), "DOCUMENT_UPLOADED", "DOCUMENT", saved.getId(), "SUCCEEDED");
            return toResponse(saved);
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCUMENT_METADATA_CONFLICT",
                    "The document metadata could not be stored.");
        }
    }

    @Transactional(readOnly = true)
    public DocumentMetadataResponse metadata(AuthenticatedUser actor, UUID documentId) {
        return protectedAccess.metadata(actor, documentId);
    }

    @Transactional(readOnly = true)
    public DocumentDownload download(AuthenticatedUser actor, UUID documentId) {
        try {
            return protectedAccess.download(actor, documentId);
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DOCUMENT_STORAGE_UNAVAILABLE",
                    "The document content is temporarily unavailable.");
        }
    }

    @Transactional(readOnly = true)
    public Page<DocumentMetadataResponse> listForStudent(AuthenticatedUser actor, UUID studentId, int page, int size) {
        accessPolicy.requireStudentAssignment(actor, studentId);
        validatePage(page, size);
        audit.recordSensitiveAccess(actor.id(), "DOCUMENT_LIST_READ", "STUDENT", studentId, "SUCCEEDED");
        return documents.findAllByStudentIdAndStatusIn(studentId,
                        java.util.List.of(DocumentStatus.AVAILABLE, DocumentStatus.QUARANTINED),
                        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")
                                .and(Sort.by(Sort.Direction.DESC, "id"))))
                .map(DocumentService::toResponse);
    }

    @Transactional
    public void archive(AuthenticatedUser actor, UUID documentId) {
        protectedAccess.authorize(actor, documentId);
        DocumentRecord document = documents.findById(documentId).orElseThrow(this::notFound);
        if (!document.getUploadedByUserId().equals(actor.id())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "The requested document was not found.");
        }
        try {
            document.archive(clock.instant());
        } catch (IllegalStateException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCUMENT_NOT_ACTIVE",
                    "Only available documents can be archived.");
        }
        audit.record(actor.id(), "DOCUMENT_ARCHIVED", "DOCUMENT", documentId, "SUCCEEDED");
    }

    @Transactional
    public DocumentMetadataResponse manuallyRelease(AuthenticatedUser actor, UUID documentId) {
        protectedAccess.authorize(actor, documentId);
        DocumentRecord document = documents.findById(documentId).orElseThrow(this::notFound);
        if (!document.getUploadedByUserId().equals(actor.id())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "The requested document was not found.");
        }
        try {
            document.manuallyRelease();
        } catch (IllegalStateException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCUMENT_NOT_RELEASABLE",
                    "The document cannot be manually released in its current state.");
        }
        audit.recordSensitiveAccess(actor.id(), "DOCUMENT_MANUALLY_RELEASED", "DOCUMENT", documentId,
                "SUCCEEDED");
        return toResponse(document);
    }

    private void registerRollbackCleanup(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    try {
                        storage.delete(key);
                    } catch (IOException | RuntimeException exception) {
                        LOGGER.error("Unable to clean up rolled-back document storage key {}", key);
                    }
                }
            }
        });
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        }
    }

    private ApiException storageFailure() {
        return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "DOCUMENT_STORAGE_FAILURE",
                "The document could not be stored.");
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "The requested document was not found.");
    }

    private static DocumentMetadataResponse toResponse(DocumentRecord record) {
        return new DocumentMetadataResponse(record.getId(), record.getOriginalFilename(), record.getMediaType(),
                record.getFileSize(), record.getCategory(), record.getStudentId(), record.getUploadedByUserId(),
                record.getSha256(), record.getStatus(), record.getScanStatus(), record.getCreatedAt(), record.getArchivedAt());
    }
}
