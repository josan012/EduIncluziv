package md.eduincluziv.document.access;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.domain.DocumentCategory;
import md.eduincluziv.document.dto.DocumentDownload;
import md.eduincluziv.document.dto.DocumentMetadataResponse;
import md.eduincluziv.document.entity.DocumentRecord;
import md.eduincluziv.document.repository.DocumentRepository;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.user.api.Role;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import java.util.Optional;

class SecureDocumentAccessProxyTest {
    @Test
    void metadataUsesTheSameSubjectContractOnlyAfterAuthorization() {
        DocumentAccess delegate = mock(DocumentAccess.class);
        DocumentRepository documents = mock(DocumentRepository.class);
        StudentAccessPolicy policy = mock(StudentAccessPolicy.class);
        AuditRecorder audit = mock(AuditRecorder.class);
        SecureDocumentAccessProxy proxy = new SecureDocumentAccessProxy(delegate, documents, policy, audit);
        UUID studentId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "assigned@example.org", "Assigned", "hash",
                Role.PSYCHOLOGIST);
        DocumentRecord record = mock(DocumentRecord.class);
        when(record.getStudentId()).thenReturn(studentId);
        DocumentMetadataResponse response = mock(DocumentMetadataResponse.class);
        when(documents.findById(documentId)).thenReturn(Optional.of(record));
        when(delegate.metadata(actor, documentId)).thenReturn(response);

        org.assertj.core.api.Assertions.assertThat(proxy.metadata(actor, documentId)).isSameAs(response);

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(policy, audit, delegate);
        order.verify(policy).requireStudentAssignment(actor, studentId);
        order.verify(delegate).metadata(actor, documentId);
        order.verify(audit).recordSensitiveAccess(actor.id(), "DOCUMENT_METADATA_READ", "DOCUMENT", documentId,
                "SUCCEEDED");
    }

    @Test
    void quarantinedDocumentIsNotDownloadedEvenForAnAssignedProfessional() throws Exception {
        DocumentAccess delegate = mock(DocumentAccess.class);
        DocumentRepository documents = mock(DocumentRepository.class);
        StudentAccessPolicy policy = mock(StudentAccessPolicy.class);
        SecureDocumentAccessProxy proxy = new SecureDocumentAccessProxy(delegate, documents, policy, mock(AuditRecorder.class));
        UUID studentId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "assigned@example.org", "Assigned", "hash",
                Role.PSYCHOLOGIST);
        DocumentRecord record = mock(DocumentRecord.class);
        when(record.getStudentId()).thenReturn(studentId);
        when(record.getStatus()).thenReturn(md.eduincluziv.document.domain.DocumentStatus.QUARANTINED);
        when(record.getScanStatus()).thenReturn(md.eduincluziv.document.domain.DocumentScanStatus.NOT_SCANNED);
        when(documents.findById(documentId)).thenReturn(Optional.of(record));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> proxy.download(actor, documentId))
                .isInstanceOf(ApiException.class);

        verify(delegate, never()).download(actor, documentId);
    }

    @Test
    void deniesBeforeDelegatingToTheStorageAccessBoundary() throws Exception {
        DocumentAccess delegate = mock(DocumentAccess.class);
        DocumentRepository documents = mock(DocumentRepository.class);
        StudentAccessPolicy policy = mock(StudentAccessPolicy.class);
        AuditRecorder audit = mock(AuditRecorder.class);
        SecureDocumentAccessProxy proxy = new SecureDocumentAccessProxy(delegate, documents, policy, audit);
        UUID studentId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(userId, "outsider@example.org", "Outsider", "hash",
                Role.PSYCHOLOGIST);
        DocumentRecord record = new DocumentRecord(UUID.randomUUID().toString(), "record.pdf", "application/pdf",
                10, DocumentCategory.STUDENT_RECORD, studentId, userId, "0".repeat(64), Instant.now());
        when(documents.findById(documentId)).thenReturn(Optional.of(record));
        doThrow(new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Not found."))
                .when(policy).requireStudentAssignment(actor, studentId);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> proxy.download(actor, documentId))
                .isInstanceOf(ApiException.class);

        verify(delegate, never()).download(actor, documentId);
        verify(audit).recordSensitiveAccess(userId, "DOCUMENT_CONTENT_READ", "DOCUMENT", documentId, "DENIED");
    }

    @Test
    void delegatesOnlyAfterResourceAuthorization() throws Exception {
        DocumentAccess delegate = mock(DocumentAccess.class);
        DocumentRepository documents = mock(DocumentRepository.class);
        StudentAccessPolicy policy = mock(StudentAccessPolicy.class);
        AuditRecorder audit = mock(AuditRecorder.class);
        SecureDocumentAccessProxy proxy = new SecureDocumentAccessProxy(delegate, documents, policy, audit);
        UUID studentId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "assigned@example.org", "Assigned", "hash",
                Role.PSYCHOLOGIST);
        DocumentRecord record = mock(DocumentRecord.class);
        when(record.getStatus()).thenReturn(md.eduincluziv.document.domain.DocumentStatus.AVAILABLE);
        when(record.getScanStatus()).thenReturn(md.eduincluziv.document.domain.DocumentScanStatus.CLEAN);
        when(record.getStudentId()).thenReturn(studentId);
        when(record.getId()).thenReturn(documentId);
        DocumentDownload result = new DocumentDownload(new java.io.ByteArrayInputStream(new byte[0]),
                "record.pdf", "application/pdf", 10);
        when(documents.findById(documentId)).thenReturn(Optional.of(record));
        when(delegate.download(actor, documentId)).thenReturn(result);

        org.assertj.core.api.Assertions.assertThat(proxy.download(actor, documentId)).isSameAs(result);

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(policy, audit, delegate);
        order.verify(policy).requireStudentAssignment(actor, studentId);
        order.verify(audit).recordSensitiveAccess(actor.id(), "DOCUMENT_CONTENT_ACCESS_AUTHORIZED", "DOCUMENT",
                documentId, "SUCCEEDED");
        order.verify(delegate).download(actor, documentId);
    }
}
