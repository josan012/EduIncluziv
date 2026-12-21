package md.eduincluziv.document.access;

import java.io.IOException;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.domain.DocumentStatus;
import md.eduincluziv.document.domain.DocumentScanStatus;
import md.eduincluziv.document.dto.DocumentDownload;
import md.eduincluziv.document.dto.DocumentMetadataResponse;
import md.eduincluziv.document.entity.DocumentRecord;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.document.repository.DocumentRepository;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.service.StudentAccessPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public final class SecureDocumentAccessProxy implements DocumentAccess {
    private final DocumentAccess delegate;
    private final DocumentRepository documents;
    private final StudentAccessPolicy accessPolicy;
    private final AuditRecorder audit;

    @Autowired
    public SecureDocumentAccessProxy(DocumentRepository documents, DocumentStorage storage,
                                     StudentAccessPolicy accessPolicy, AuditRecorder audit) {
        this(new DefaultDocumentAccess(documents, storage), documents, accessPolicy, audit);
    }

    SecureDocumentAccessProxy(DocumentAccess delegate, DocumentRepository documents,
                              StudentAccessPolicy accessPolicy, AuditRecorder audit) {
        this.delegate = delegate;
        this.documents = documents;
        this.accessPolicy = accessPolicy;
        this.audit = audit;
    }

    @Override
    public DocumentMetadataResponse metadata(AuthenticatedUser actor, UUID documentId) {
        DocumentRecord record = authorizedRecord(actor, documentId, "DOCUMENT_METADATA_READ");
        DocumentMetadataResponse response = delegate.metadata(actor, documentId);
        audit.recordSensitiveAccess(actor.id(), "DOCUMENT_METADATA_READ", "DOCUMENT", documentId, "SUCCEEDED");
        return response;
    }

    @Override
    public DocumentDownload download(AuthenticatedUser actor, UUID documentId) throws IOException {
        DocumentRecord record = authorizedRecord(actor, documentId, "DOCUMENT_CONTENT_READ");
        if (record.getStatus() != DocumentStatus.AVAILABLE || record.getScanStatus() != DocumentScanStatus.CLEAN) {
            audit.recordSensitiveAccess(actor.id(), "DOCUMENT_CONTENT_READ", "DOCUMENT", documentId, "QUARANTINED");
            throw new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "The requested document was not found.");
        }
        audit.recordSensitiveAccess(actor.id(), "DOCUMENT_CONTENT_ACCESS_AUTHORIZED", "DOCUMENT", documentId,
                "SUCCEEDED");
        try {
            return delegate.download(actor, documentId);
        } catch (IOException exception) {
            audit.recordSensitiveAccess(actor.id(), "DOCUMENT_CONTENT_READ", "DOCUMENT", documentId,
                    "STORAGE_FAILURE");
            throw exception;
        }
    }

    @Override
    public void authorize(AuthenticatedUser actor, UUID documentId) {
        DocumentRecord record = authorizedRecord(actor, documentId, "DOCUMENT_ACCESS_CHECK");
        audit.recordSensitiveAccess(actor.id(), "DOCUMENT_ACCESS_CHECK", "DOCUMENT", record.getId(), "SUCCEEDED");
    }

    private DocumentRecord authorizedRecord(AuthenticatedUser actor, UUID documentId, String action) {
        DocumentRecord record;
        try {
            record = documents.findById(documentId).orElseThrow(() -> new IllegalArgumentException("document not found"));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "The requested document was not found.");
        }
        try {
            accessPolicy.requireStudentAssignment(actor, record.getStudentId());
        } catch (RuntimeException exception) {
            audit.recordSensitiveAccess(actor.id(), action, "DOCUMENT", documentId, "DENIED");
            throw exception;
        }
        return record;
    }
}
