package md.eduincluziv.document.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.access.DocumentAccess;
import md.eduincluziv.document.domain.DocumentCategory;
import md.eduincluziv.document.domain.DocumentStatus;
import md.eduincluziv.document.entity.DocumentRecord;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.document.repository.DocumentRepository;
import md.eduincluziv.document.validator.DocumentUploadContext;
import md.eduincluziv.document.validator.DocumentValidationChain;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.user.api.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class DocumentServiceTest {
    @AfterEach
    void clearTransactionSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void deletesStoredFileWhenMetadataPersistenceFailsAndTransactionRollsBack() throws Exception {
        DocumentRepository documents = mock(DocumentRepository.class);
        StudentRepository students = mock(StudentRepository.class);
        StudentAccessPolicy policy = mock(StudentAccessPolicy.class);
        DocumentValidationChain chain = mock(DocumentValidationChain.class);
        DocumentStorage storage = mock(DocumentStorage.class);
        DocumentAccess access = mock(DocumentAccess.class);
        AuditRecorder audit = mock(AuditRecorder.class);
        UUID studentId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "staff@example.org", "Staff", "hash",
                Role.PSYCHOLOGIST);
        byte[] content = "%PDF-1.7\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        when(students.findByIdAndArchivedAtIsNull(studentId)).thenReturn(Optional.of(mock(Student.class)));
        when(documents.saveAndFlush(any(DocumentRecord.class))).thenThrow(new DataIntegrityViolationException("db"));
        doAnswer(invocation -> {
            DocumentUploadContext context = invocation.getArgument(0);
            context.safeFilename("doc.pdf");
            context.mediaType("application/pdf");
            context.bytes(content);
            return null;
        }).when(chain).validate(any(DocumentUploadContext.class));
        DocumentService service = new DocumentService(documents, students, policy, chain, storage, access, audit,
                Clock.systemUTC());
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);

        assertThatThrownBy(() -> service.upload(actor, studentId, DocumentCategory.ASSESSMENT,
                new MockMultipartFile("file", "doc.pdf", "application/pdf", content)))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode()).isEqualTo("DOCUMENT_METADATA_CONFLICT");

        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
        org.mockito.ArgumentCaptor<String> key = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(storage).delete(key.capture());
        org.assertj.core.api.Assertions.assertThat(UUID.fromString(key.getValue())).isNotNull();
    }

    @Test
    void authorizationFailureStopsUploadBeforeStorageWrite() throws Exception {
        DocumentStorage storage = mock(DocumentStorage.class);
        StudentAccessPolicy policy = mock(StudentAccessPolicy.class);
        doAnswer(invocation -> { throw new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Not found."); })
                .when(policy).requireProfessional(any());
        DocumentService service = new DocumentService(mock(DocumentRepository.class), mock(StudentRepository.class),
                policy, mock(DocumentValidationChain.class), storage, mock(DocumentAccess.class),
                mock(AuditRecorder.class), Clock.systemUTC());
        AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "outside@example.org", "Outside", "hash",
                Role.PSYCHOLOGIST);

        assertThatThrownBy(() -> service.upload(actor, UUID.randomUUID(), DocumentCategory.OTHER,
                new MockMultipartFile("file", "doc.pdf", "application/pdf", new byte[] {1})))
                .isInstanceOf(ApiException.class);

        verify(storage, org.mockito.Mockito.never()).store(any(), any());
    }

    @Test
    void validDocumentIsStoredWithIntegrityMetadataAndQuarantinedUntilScanPolicyIsAvailable() throws Exception {
        DocumentRepository documents = mock(DocumentRepository.class);
        StudentRepository students = mock(StudentRepository.class);
        DocumentStorage storage = mock(DocumentStorage.class);
        DocumentValidationChain chain = mock(DocumentValidationChain.class);
        UUID studentId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "staff@example.org", "Staff", "hash",
                Role.PSYCHOLOGIST);
        byte[] content = "%PDF-1.7\nexample\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        when(students.findByIdAndArchivedAtIsNull(studentId)).thenReturn(Optional.of(mock(Student.class)));
        doAnswer(invocation -> {
            DocumentUploadContext context = invocation.getArgument(0);
            context.safeFilename("report.pdf");
            context.mediaType("application/pdf");
            context.bytes(content);
            return null;
        }).when(chain).validate(any(DocumentUploadContext.class));
        when(documents.saveAndFlush(any(DocumentRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
        DocumentService service = new DocumentService(documents, students, mock(StudentAccessPolicy.class), chain,
                storage, mock(DocumentAccess.class), mock(AuditRecorder.class), Clock.systemUTC());
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);

        var response = service.upload(actor, studentId, DocumentCategory.ASSESSMENT,
                new MockMultipartFile("file", "report.pdf", "application/pdf", content));

        org.assertj.core.api.Assertions.assertThat(response.status()).isEqualTo(DocumentStatus.QUARANTINED);
        org.assertj.core.api.Assertions.assertThat(response.sha256()).hasSize(64);
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        }
        verify(storage, org.mockito.Mockito.never()).delete(any(String.class));
        verify(storage).store(any(String.class), any(java.io.InputStream.class));
    }
}
