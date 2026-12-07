package md.eduincluziv.regulation.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.regulation.domain.RegulationCategory;
import md.eduincluziv.regulation.domain.RegulationStatus;
import md.eduincluziv.regulation.dto.RegulationMetadataRequest;
import md.eduincluziv.regulation.dto.RegulationResponse;
import md.eduincluziv.regulation.entity.Regulation;
import md.eduincluziv.regulation.repository.RegulationRepository;
import md.eduincluziv.regulation.repository.RegulationSpecifications;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class RegulationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RegulationService.class);
    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;
    private static final Set<Role> ACTIVE_ROLES = Set.copyOf(EnumSet.allOf(Role.class));

    private final RegulationRepository regulations;
    private final UserAccessService access;
    private final DocumentStorage storage;
    private final Clock clock;
    private final AuditService audit;

    public RegulationService(RegulationRepository regulations, UserAccessService access, DocumentStorage storage,
                             Clock clock, AuditService audit) {
        this.regulations = regulations;
        this.access = access;
        this.storage = storage;
        this.clock = clock;
        this.audit = audit;
    }

    @Transactional
    public RegulationResponse create(AuthenticatedUser actor, RegulationMetadataRequest request, MultipartFile file) {
        requireAdministrator(actor);
        byte[] bytes = read(file);
        String filename = safeFilename(file.getOriginalFilename());
        validatePdfSignature(bytes);
        validateEffectiveDates(request);

        String storageKey = UUID.randomUUID().toString();
        try {
            storage.store(storageKey, new ByteArrayInputStream(bytes));
        } catch (IOException | RuntimeException exception) {
            deleteStoredArtifact(storageKey);
            throw unavailable();
        }
        registerRollbackCleanup(storageKey);

        Regulation regulation = regulations.save(new Regulation(request.title(), request.description(),
                request.category(), storageKey, filename, MediaType.APPLICATION_PDF_VALUE, bytes.length,
                sha256(bytes), request.effectiveFrom(), request.effectiveTo(), actor.id(), request.visibleRoles(),
                clock.instant()));
        audit.record(actor.id(), "REGULATION_CREATED", "REGULATION", regulation.getId(), "SUCCEEDED");
        return response(regulation);
    }

    @Transactional(readOnly = true)
    public Page<RegulationResponse> list(AuthenticatedUser actor, RegulationCategory category, String title,
                                        int page, int size) {
        Role role = requireActive(actor);
        bounds(page, size);
        return regulations.findAll(RegulationSpecifications.visibleTo(role, category, title),
                        PageRequest.of(page, size, Sort.by("title").ascending()))
                .map(RegulationService::response);
    }

    @Transactional(readOnly = true)
    public RegulationResponse get(AuthenticatedUser actor, UUID id) {
        return response(authorized(actor, id));
    }

    @Transactional
    public RegulationResponse update(AuthenticatedUser actor, UUID id, RegulationMetadataRequest request) {
        requireAdministrator(actor);
        validateEffectiveDates(request);
        Regulation regulation = regulations.findById(id).orElseThrow(this::missing);
        try {
            regulation.updateMetadata(request.title(), request.description(), request.category(),
                    request.effectiveFrom(), request.effectiveTo(), request.visibleRoles(), clock.instant());
        } catch (IllegalStateException exception) {
            throw conflict();
        }
        audit.record(actor.id(), "REGULATION_UPDATED", "REGULATION", id, "SUCCEEDED");
        return response(regulation);
    }

    @Transactional
    public void archive(AuthenticatedUser actor, UUID id) {
        requireAdministrator(actor);
        Regulation regulation = regulations.findById(id).orElseThrow(this::missing);
        try {
            regulation.archive(clock.instant());
        } catch (IllegalStateException exception) {
            throw conflict();
        }
        audit.record(actor.id(), "REGULATION_ARCHIVED", "REGULATION", id, "SUCCEEDED");
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> download(AuthenticatedUser actor, UUID id) {
        Regulation regulation = authorized(actor, id);
        audit.recordSensitiveAccess(actor.id(), "REGULATION_CONTENT_READ", "REGULATION", id, "SUCCEEDED");
        try (InputStream input = storage.read(regulation.getStorageKey())) {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename(regulation.getOriginalFilename()).build().toString())
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .header("X-Content-Type-Options", "nosniff")
                    .body(input.readAllBytes());
        } catch (IOException exception) {
            throw unavailable();
        }
    }

    private Regulation authorized(AuthenticatedUser actor, UUID id) {
        Role role = requireActive(actor);
        Regulation regulation = regulations.findByIdAndStatus(id, RegulationStatus.ACTIVE).orElseThrow(this::missing);
        if (role != Role.ADMIN && !regulation.getVisibleRoles().isEmpty()
                && !regulation.getVisibleRoles().contains(role)) {
            throw missing();
        }
        return regulation;
    }

    private Role requireActive(AuthenticatedUser actor) {
        if (actor == null) {
            throw denied();
        }
        return access.requireActiveRole(actor.id(), ACTIVE_ROLES);
    }

    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null) {
            throw denied();
        }
        access.requireActiveRole(actor.id(), Set.of(Role.ADMIN));
    }

    private byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw invalid();
        }
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0 || bytes.length > MAX_FILE_SIZE_BYTES) {
                throw invalid();
            }
            return bytes;
        } catch (IOException exception) {
            throw invalid();
        }
    }

    private String safeFilename(String filename) {
        if (filename == null || filename.isBlank() || filename.length() > 255
                || filename.contains("/") || filename.contains("\\") || filename.contains("..")
                || filename.chars().anyMatch(Character::isISOControl)
                || !filename.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw invalid();
        }
        return filename;
    }

    private void validatePdfSignature(byte[] bytes) {
        byte[] signature = {'%', 'P', 'D', 'F', '-'};
        if (bytes.length < signature.length || !Arrays.equals(Arrays.copyOf(bytes, signature.length), signature)) {
            throw invalid();
        }
    }

    private void validateEffectiveDates(RegulationMetadataRequest request) {
        if (request == null || (request.effectiveFrom() != null && request.effectiveTo() != null
                && request.effectiveTo().isBefore(request.effectiveFrom()))) {
            throw invalid();
        }
    }

    private void bounds(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw invalid();
        }
    }

    private void registerRollbackCleanup(String storageKey) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    deleteStoredArtifact(storageKey);
                }
            }
        });
    }

    private void deleteStoredArtifact(String storageKey) {
        try {
            storage.delete(storageKey);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Regulation artifact cleanup failed; exceptionType={}", exception.getClass().getName());
        }
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private static RegulationResponse response(Regulation regulation) {
        return new RegulationResponse(regulation.getId(), regulation.getTitle(), regulation.getDescription(),
                regulation.getCategory(), regulation.getOriginalFilename(), regulation.getMediaType(),
                regulation.getFileSize(), regulation.getSha256(), regulation.getStatus(), regulation.getEffectiveFrom(),
                regulation.getEffectiveTo(), regulation.getVisibleRoles(), regulation.getCreatedAt(),
                regulation.getVersion());
    }

    private ApiException invalid() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REGULATION_REQUEST",
                "The regulation request is invalid.");
    }

    private ApiException conflict() {
        return new ApiException(HttpStatus.CONFLICT, "REGULATION_STATE_CONFLICT",
                "The requested operation is not valid for the regulation's current state.");
    }

    private ApiException denied() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED",
                "You are not authorized to access this resource.");
    }

    private ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "REGULATION_NOT_FOUND", "The document was not found.");
    }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "REGULATION_STORAGE_UNAVAILABLE",
                "The document is temporarily unavailable.");
    }
}
