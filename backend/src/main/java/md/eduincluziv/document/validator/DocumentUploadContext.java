package md.eduincluziv.document.validator;

import java.util.UUID;
import md.eduincluziv.document.domain.DocumentCategory;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.web.multipart.MultipartFile;

public final class DocumentUploadContext {
    private final AuthenticatedUser actor;
    private final UUID studentId;
    private final DocumentCategory category;
    private final MultipartFile file;
    private String safeFilename;
    private String mediaType;
    private byte[] bytes;

    public DocumentUploadContext(AuthenticatedUser actor, UUID studentId, DocumentCategory category, MultipartFile file) {
        this.actor = actor;
        this.studentId = studentId;
        this.category = category;
        this.file = file;
    }

    public AuthenticatedUser actor() { return actor; }
    public UUID studentId() { return studentId; }
    public DocumentCategory category() { return category; }
    public MultipartFile file() { return file; }
    public String safeFilename() { return safeFilename; }
    public void safeFilename(String value) { safeFilename = value; }
    public String mediaType() { return mediaType; }
    public void mediaType(String value) { mediaType = value; }
    public byte[] bytes() { return bytes; }
    public void bytes(byte[] value) { bytes = value; }
}
