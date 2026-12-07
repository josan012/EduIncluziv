package md.eduincluziv.blog.infrastructure;

import java.util.Set;
import md.eduincluziv.blog.repository.BlogAttachmentRepository;
import md.eduincluziv.document.infrastructure.StoredArtifactKeyProvider;
import org.springframework.stereotype.Component;

@Component
public final class BlogArtifactKeyProvider implements StoredArtifactKeyProvider {
    private final BlogAttachmentRepository attachments;
    public BlogArtifactKeyProvider(BlogAttachmentRepository attachments) { this.attachments = attachments; }
    @Override public Set<String> referencedStorageKeys() { return attachments.findAllStorageKeys(); }
}
