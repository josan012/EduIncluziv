package md.eduincluziv.document.access;

import java.io.IOException;
import java.util.UUID;
import md.eduincluziv.document.dto.DocumentDownload;
import md.eduincluziv.document.dto.DocumentMetadataResponse;
import md.eduincluziv.common.security.ActorIdentity;

public interface DocumentAccess {
    DocumentMetadataResponse metadata(ActorIdentity actor, UUID documentId);
    DocumentDownload download(ActorIdentity actor, UUID documentId) throws IOException;
    void authorize(ActorIdentity actor, UUID documentId);
}
