package md.eduincluziv.document.service;

import java.io.IOException;
import java.util.Set;
import java.time.Duration;
import java.time.Instant;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.document.domain.DocumentStatus;
import md.eduincluziv.document.dto.DocumentReconciliationResponse;
import md.eduincluziv.document.entity.DocumentRecord;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.document.infrastructure.StorageReferenceCatalog;
import md.eduincluziv.document.repository.DocumentRepository;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.service.StudentAccessPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DocumentReconciliationService {
    private static final Logger LOGGER = LoggerFactory.getLogger(DocumentReconciliationService.class);
    private static final Duration ORPHAN_GRACE_PERIOD = Duration.ofHours(1);
    private final DocumentRepository documents;
    private final DocumentStorage storage;
    private final StorageReferenceCatalog storageReferences;
    private final StudentAccessPolicy accessPolicy;
    private final AuditRecorder audit;

    public DocumentReconciliationService(DocumentRepository documents, DocumentStorage storage,
                                          StorageReferenceCatalog storageReferences,
                                          StudentAccessPolicy accessPolicy, AuditRecorder audit) {
        this.documents = documents;
        this.storage = storage;
        this.storageReferences = storageReferences;
        this.accessPolicy = accessPolicy;
        this.audit = audit;
    }

    @Transactional
    public DocumentReconciliationResponse reconcile(AuthenticatedUser actor) {
        accessPolicy.requireAdministrator(actor);
        try {
            Set<String> knownKeys = storageReferences.allReferencedKeys();
            Set<String> storedKeys = storage.listKeys();
            int staleTemporaryFiles = storage.cleanupStaleUploads(Instant.now().minus(Duration.ofHours(1)));
            int deleted = 0;
            int failures = 0;
            int deferred = 0;
            for (String key : storedKeys) {
                if (!knownKeys.contains(key)) {
                    try {
                        if (!storage.isOlderThan(key, Instant.now().minus(ORPHAN_GRACE_PERIOD))) {
                            deferred++;
                            continue;
                        }
                        storage.delete(key);
                        deleted++;
                    } catch (IOException exception) {
                        failures++;
                        LOGGER.error("Document orphan cleanup failed for storage key {}", key);
                    }
                }
            }
            int missing = 0;
            for (DocumentRecord document : documents.findAllByStatusIn(
                    java.util.List.of(DocumentStatus.AVAILABLE, DocumentStatus.QUARANTINED))) {
                if (!storedKeys.contains(document.getStorageKey())) {
                    document.markStorageMissing();
                    missing++;
                }
            }
            audit.record(actor.id(), "DOCUMENT_STORAGE_RECONCILIATION", "DOCUMENT_STORAGE", null,
                    failures == 0 ? "SUCCEEDED" : "PARTIAL");
            return new DocumentReconciliationResponse(deleted, failures, deferred, staleTemporaryFiles, missing);
        } catch (IOException exception) {
            LOGGER.error("Document storage reconciliation could not enumerate private storage");
            throw new IllegalStateException("Document storage reconciliation failed.");
        }
    }
}
