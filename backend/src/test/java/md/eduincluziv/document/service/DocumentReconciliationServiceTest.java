package md.eduincluziv.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.document.domain.DocumentCategory;
import md.eduincluziv.document.domain.DocumentStatus;
import md.eduincluziv.document.entity.DocumentRecord;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.document.infrastructure.StorageReferenceCatalog;
import md.eduincluziv.document.repository.DocumentRepository;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.user.api.Role;
import org.junit.jupiter.api.Test;

class DocumentReconciliationServiceTest {
    @Test
    void removesOrphansAndMarksMissingStoredDocumentsWithoutLoggingContent() throws Exception {
        DocumentRepository documents = mock(DocumentRepository.class);
        DocumentStorage storage = mock(DocumentStorage.class);
        StorageReferenceCatalog references = mock(StorageReferenceCatalog.class);
        StudentAccessPolicy access = mock(StudentAccessPolicy.class);
        AuditRecorder audit = mock(AuditRecorder.class);
        String knownKey = UUID.randomUUID().toString();
        String orphanKey = UUID.randomUUID().toString();
        DocumentRecord missing = new DocumentRecord(knownKey, "confidential.pdf", "application/pdf", 10,
                DocumentCategory.OTHER, UUID.randomUUID(), UUID.randomUUID(), "0".repeat(64), Instant.now());
        when(references.allReferencedKeys()).thenReturn(Set.of(knownKey));
        when(storage.listKeys()).thenReturn(Set.of(orphanKey));
        when(storage.isOlderThan(org.mockito.ArgumentMatchers.eq(orphanKey),
                org.mockito.ArgumentMatchers.any(Instant.class))).thenReturn(true);
        when(documents.findAllByStatusIn(List.of(DocumentStatus.AVAILABLE, DocumentStatus.QUARANTINED)))
                .thenReturn(List.of(missing));
        AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), "admin@example.org", "Admin", "hash",
                Role.ADMIN);

        var result = new DocumentReconciliationService(documents, storage, references, access, audit).reconcile(admin);

        assertThat(result.orphanFilesDeleted()).isEqualTo(1);
        assertThat(result.recordsMarkedMissing()).isEqualTo(1);
        assertThat(missing.getStatus()).isEqualTo(DocumentStatus.STORAGE_MISSING);
        verify(storage).delete(orphanKey);
        verify(access).requireAdministrator(admin);
    }

    @Test
    void reportsOrphanDeletionFailureForLaterRetry() throws Exception {
        DocumentRepository documents = mock(DocumentRepository.class);
        DocumentStorage storage = mock(DocumentStorage.class);
        StorageReferenceCatalog references = mock(StorageReferenceCatalog.class);
        StudentAccessPolicy access = mock(StudentAccessPolicy.class);
        when(references.allReferencedKeys()).thenReturn(Set.of());
        String orphanKey = UUID.randomUUID().toString();
        when(storage.listKeys()).thenReturn(Set.of(orphanKey));
        when(storage.isOlderThan(org.mockito.ArgumentMatchers.eq(orphanKey),
                org.mockito.ArgumentMatchers.any(Instant.class))).thenReturn(true);
        org.mockito.Mockito.doThrow(new java.io.IOException("private storage unavailable"))
                .when(storage).delete(orphanKey);
        AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), "admin@example.org", "Admin", "hash",
                Role.ADMIN);

        var result = new DocumentReconciliationService(documents, storage, references, access, mock(AuditRecorder.class))
                .reconcile(admin);

        assertThat(result.orphanFilesDeleted()).isZero();
        assertThat(result.orphanDeleteFailures()).isEqualTo(1);
    }

    @Test
    void defersRecentOrphanToProtectAnUploadWhoseDatabaseTransactionHasNotCommitted() throws Exception {
        DocumentRepository documents = mock(DocumentRepository.class);
        DocumentStorage storage = mock(DocumentStorage.class);
        StorageReferenceCatalog references = mock(StorageReferenceCatalog.class);
        StudentAccessPolicy access = mock(StudentAccessPolicy.class);
        String recentKey = UUID.randomUUID().toString();
        when(references.allReferencedKeys()).thenReturn(Set.of());
        when(storage.listKeys()).thenReturn(Set.of(recentKey));
        when(storage.isOlderThan(org.mockito.ArgumentMatchers.eq(recentKey),
                org.mockito.ArgumentMatchers.any(Instant.class))).thenReturn(false);
        AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), "admin@example.org", "Admin", "hash",
                Role.ADMIN);

        var result = new DocumentReconciliationService(documents, storage, references, access, mock(AuditRecorder.class))
                .reconcile(admin);

        assertThat(result.orphanFilesDeleted()).isZero();
        assertThat(result.orphanFilesDeferred()).isEqualTo(1);
        org.mockito.Mockito.verify(storage, org.mockito.Mockito.never()).delete(recentKey);
    }
}
