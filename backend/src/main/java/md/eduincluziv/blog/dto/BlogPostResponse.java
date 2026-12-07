package md.eduincluziv.blog.dto;
import java.time.Instant; import java.util.Set; import java.util.UUID; import md.eduincluziv.blog.domain.BlogPostStatus; import md.eduincluziv.user.domain.Role;
public record BlogPostResponse(UUID id, UUID authorId, String title, String bodyHtml, BlogPostStatus status, Set<Role> visibleRoles, Instant createdAt, Instant publishedAt, long version) {}
