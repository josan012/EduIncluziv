package md.eduincluziv.blog.entity;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import md.eduincluziv.blog.domain.BlogPostStatus;
import md.eduincluziv.user.domain.Role;

@Entity
@Table(name = "blog_posts")
public class BlogPost {
    @Id private UUID id;
    @Column(name = "author_user_id", nullable = false) private UUID authorUserId;
    @Column(nullable = false, length = 200) private String title;
    @Column(name = "body_html", nullable = false, columnDefinition = "text") private String bodyHtml;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private BlogPostStatus status;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "published_at") private Instant publishedAt;
    @Column(name = "archived_at") private Instant archivedAt;
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "blog_post_visible_roles", joinColumns = @JoinColumn(name = "blog_post_id"))
    @Enumerated(EnumType.STRING) @Column(name = "role", nullable = false, length = 32)
    private Set<Role> visibleRoles = new HashSet<>();
    @Version private long version;

    protected BlogPost() { }

    public BlogPost(UUID authorUserId, String title, String bodyHtml, Set<Role> visibleRoles, Instant now) {
        if (authorUserId == null || title == null || title.isBlank() || bodyHtml == null || bodyHtml.isBlank() || now == null)
            throw new IllegalArgumentException("A blog post requires an author, title, content and timestamp.");
        this.id = UUID.randomUUID();
        this.authorUserId = authorUserId;
        this.title = title.trim();
        this.bodyHtml = bodyHtml;
        this.visibleRoles = new HashSet<>(visibleRoles == null ? Set.of() : visibleRoles);
        this.status = BlogPostStatus.DRAFT;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String title, String bodyHtml, Set<Role> visibleRoles, Instant now) {
        if (status == BlogPostStatus.ARCHIVED) throw new IllegalStateException("Archived posts are read-only.");
        if (title == null || title.isBlank() || bodyHtml == null || bodyHtml.isBlank())
            throw new IllegalArgumentException("A post title and content are required.");
        this.title = title.trim(); this.bodyHtml = bodyHtml;
        this.visibleRoles.clear(); this.visibleRoles.addAll(visibleRoles == null ? Set.of() : visibleRoles);
        this.updatedAt = now;
    }

    public void publish(Instant now) {
        if (status != BlogPostStatus.DRAFT) throw new IllegalStateException("Only drafts can be published.");
        status = BlogPostStatus.PUBLISHED; publishedAt = now; updatedAt = now;
    }

    public void archive(Instant now) {
        if (status == BlogPostStatus.ARCHIVED) throw new IllegalStateException("Post is already archived.");
        status = BlogPostStatus.ARCHIVED; archivedAt = now; updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getAuthorUserId() { return authorUserId; }
    public String getTitle() { return title; }
    public String getBodyHtml() { return bodyHtml; }
    public BlogPostStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getPublishedAt() { return publishedAt; }
    public Instant getArchivedAt() { return archivedAt; }
    public Set<Role> getVisibleRoles() { return Set.copyOf(visibleRoles); }
    public long getVersion() { return version; }
}
