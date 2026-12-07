package md.eduincluziv.document.access;

import java.io.IOException;
import java.util.UUID;
import md.eduincluziv.document.dto.DocumentDownload;
import md.eduincluziv.document.dto.DocumentMetadataResponse;
import md.eduincluziv.security.AuthenticatedUser;

public interface DocumentAccess {
    DocumentMetadataResponse metadata(AuthenticatedUser actor, UUID documentId);
    DocumentDownload download(AuthenticatedUser actor, UUID documentId) throws IOException;
    void authorize(AuthenticatedUser actor, UUID documentId);
}
