package md.eduincluziv.document.validator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.domain.DocumentCategory;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.user.domain.Role;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class DocumentValidationChainTest {
    private final StudentAccessPolicy access = mock(StudentAccessPolicy.class);
    private final DocumentValidationChain chain = new DocumentValidationChain(List.of(
            new DocumentAccessValidationHandler(access), new FileSizeValidationHandler(1024),
            new FilenameValidationHandler(), new FileTypeValidationHandler(), new FileContentValidationHandler()));
    private final AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "pro@example.org", "Pro", "hash",
            Role.PSYCHOLOGIST);

    @Test
    void validatesAuthorizedPdfAndDetectsMediaContent() {
        byte[] pdf = "%PDF-1.7\nexample\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        DocumentUploadContext context = new DocumentUploadContext(actor, UUID.randomUUID(),
                DocumentCategory.STUDENT_RECORD, new MockMultipartFile("file", "résumé.pdf", "application/pdf", pdf));

        chain.validate(context);

        assertThat(context.safeFilename()).isEqualTo("résumé.pdf");
        assertThat(context.mediaType()).isEqualTo("application/pdf");
        assertThat(context.bytes()).containsExactly(pdf);
    }

    @Test
    void accessValidationRunsBeforeFilenameOrContentReads() {
        MultipartFile file = mock(MultipartFile.class);
        UUID studentId = UUID.randomUUID();
        doThrow(new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Not found."))
                .when(access).requireStudentAssignment(actor, studentId);
        DocumentUploadContext context = new DocumentUploadContext(actor, studentId, DocumentCategory.OTHER, file);

        assertThatThrownBy(() -> chain.validate(context)).isInstanceOf(ApiException.class);

        verify(file, never()).getSize();
        verify(file, never()).getOriginalFilename();
    }

    @Test
    void rejectsTraversalNameAndExtensionContentMismatch() {
        byte[] pdf = "%PDF-1.7\nexample\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        DocumentUploadContext traversal = new DocumentUploadContext(actor, UUID.randomUUID(),
                DocumentCategory.OTHER, new MockMultipartFile("file", "../private.pdf", "application/pdf", pdf));
        assertThatThrownBy(() -> chain.validate(traversal)).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode()).isEqualTo("DOCUMENT_FILENAME_NOT_ALLOWED");

        DocumentUploadContext mismatch = new DocumentUploadContext(actor, UUID.randomUUID(),
                DocumentCategory.OTHER, new MockMultipartFile("file", "spoof.png", "image/png", pdf));
        assertThatThrownBy(() -> chain.validate(mismatch)).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode()).isEqualTo("DOCUMENT_CONTENT_MISMATCH");
    }

    @Test
    void rejectsOversizedUploadBeforeReadingFilename() {
        MultipartFile file = mock(MultipartFile.class);
        when(file.getSize()).thenReturn(1025L);
        DocumentUploadContext context = new DocumentUploadContext(actor, UUID.randomUUID(), DocumentCategory.OTHER, file);

        assertThatThrownBy(() -> chain.validate(context)).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode()).isEqualTo("DOCUMENT_SIZE_NOT_ALLOWED");
        verify(file, never()).getOriginalFilename();
    }
}
