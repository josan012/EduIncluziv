package md.eduincluziv.blog.entity;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "blog_attachments")
public class BlogAttachment {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "blog_post_id", nullable = false)
    private BlogPost post;
    @Column(name = "storage_key", nullable = false, unique = true, length = 36) private String storageKey;
    @Column(name = "original_filename", nullable = false, length = 255) private String originalFilename;
    @Column(name = "media_type", nullable = false, length = 32) private String mediaType;
    @Column(name = "file_size", nullable = false) private long fileSize;
    @Column(name = "sha256", nullable = false, length = 64) private String sha256;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected BlogAttachment() { }
    public BlogAttachment(BlogPost post, String storageKey, String originalFilename, String mediaType,
                          long fileSize, String sha256, Instant createdAt) {
        this.id = UUID.randomUUID(); this.post = post; this.storageKey = storageKey;
        this.originalFilename = originalFilename; this.mediaType = mediaType;
        this.fileSize = fileSize; this.sha256 = sha256; this.createdAt = createdAt;
    }
    public UUID getId() { return id; }
    public BlogPost getPost() { return post; }
    public String getStorageKey() { return storageKey; }
    public String getOriginalFilename() { return originalFilename; }
    public String getMediaType() { return mediaType; }
    public long getFileSize() { return fileSize; }
    public String getSha256() { return sha256; }
    public Instant getCreatedAt() { return createdAt; }
}
