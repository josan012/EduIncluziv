package md.eduincluziv.blog.service;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.blog.domain.BlogPostStatus;
import md.eduincluziv.blog.domain.BlogContentSanitizer;
import md.eduincluziv.blog.dto.BlogPostResponse;
import md.eduincluziv.blog.dto.SaveBlogPostRequest;
import md.eduincluziv.blog.entity.BlogPost;
import md.eduincluziv.blog.event.BlogPostPublishedEvent;
import md.eduincluziv.blog.repository.BlogPostRepository;
import md.eduincluziv.blog.repository.BlogPostSpecifications;
import md.eduincluziv.common.event.AfterCommitEventPublisher;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BlogPostService {

    private static final Set<Role> WRITERS = Set.of(
            Role.ADMIN, Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER);
    private static final Set<Role> ACTIVE_ROLES = Set.copyOf(EnumSet.allOf(Role.class));

    private final BlogPostRepository posts;
    private final UserAccessService access;
    private final BlogContentSanitizer sanitizer;
    private final Clock clock;
    private final AfterCommitEventPublisher events;
    private final AuditService audit;

    public BlogPostService(BlogPostRepository posts, UserAccessService access, BlogContentSanitizer sanitizer,
                           Clock clock, AfterCommitEventPublisher events, AuditService audit) {
        this.posts = posts;
        this.access = access;
        this.sanitizer = sanitizer;
        this.clock = clock;
        this.events = events;
        this.audit = audit;
    }

    @Transactional
    public BlogPostResponse create(AuthenticatedUser actor, SaveBlogPostRequest request) {
        Role role = active(actor);
        requireWriter(role);
        BlogPost post = posts.save(new BlogPost(actor.id(), request.title(), sanitizer.sanitize(request.bodyHtml()),
                safeRoles(request.visibleRoles()), clock.instant()));
        audit.record(actor.id(), "BLOG_POST_CREATED", "BLOG_POST", post.getId(), "SUCCEEDED");
        return response(post);
    }

    @Transactional(readOnly = true)
    public BlogPostResponse get(AuthenticatedUser actor, UUID id) {
        Role role = active(actor);
        BlogPost post = posts.findById(id).orElseThrow(this::missing);
        if (!canView(actor, role, post)) {
            throw missing();
        }
        return response(post);
    }

    @Transactional(readOnly = true)
    public Page<BlogPostResponse> list(AuthenticatedUser actor, BlogPostStatus status, UUID author,
                                       Instant publishedFrom, Instant publishedTo, int page, int size) {
        Role role = active(actor);
        bounds(page, size);
        if (publishedFrom != null && publishedTo != null && !publishedFrom.isBefore(publishedTo)) {
            throw bad();
        }
        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        return posts.findAll(BlogPostSpecifications.visibleTo(actor.id(), role, status, author,
                        publishedFrom, publishedTo), PageRequest.of(page, size, sort))
                .map(BlogPostService::response);
    }

    @Transactional
    public BlogPostResponse update(AuthenticatedUser actor, UUID id, SaveBlogPostRequest request) {
        Role role = active(actor);
        requireWriter(role);
        BlogPost post = ownedPost(actor, role, id);
        try {
            post.update(request.title(), sanitizer.sanitize(request.bodyHtml()), safeRoles(request.visibleRoles()),
                    clock.instant());
        } catch (IllegalStateException exception) {
            throw conflict();
        } catch (IllegalArgumentException exception) {
            throw bad();
        }
        audit.record(actor.id(), "BLOG_POST_UPDATED", "BLOG_POST", id, "SUCCEEDED");
        return response(post);
    }

    @Transactional
    public BlogPostResponse publish(AuthenticatedUser actor, UUID id) {
        Role role = active(actor);
        requireWriter(role);
        BlogPost post = ownedPost(actor, role, id);
        Instant publishedAt = clock.instant();
        try {
            post.publish(publishedAt);
        } catch (IllegalStateException exception) {
            throw conflict();
        }
        audit.record(actor.id(), "BLOG_POST_PUBLISHED", "BLOG_POST", id, "SUCCEEDED");
        events.publish(new BlogPostPublishedEvent(UUID.randomUUID(), actor.id(), id, publishedAt));
        return response(post);
    }

    @Transactional
    public void archive(AuthenticatedUser actor, UUID id) {
        Role role = active(actor);
        requireWriter(role);
        BlogPost post = ownedPost(actor, role, id);
        try {
            post.archive(clock.instant());
        } catch (IllegalStateException exception) {
            throw conflict();
        }
        audit.record(actor.id(), "BLOG_POST_ARCHIVED", "BLOG_POST", id, "SUCCEEDED");
    }

    private BlogPost ownedPost(AuthenticatedUser actor, Role role, UUID id) {
        BlogPost post = posts.findById(id).orElseThrow(this::missing);
        if (role != Role.ADMIN && !post.getAuthorUserId().equals(actor.id())) {
            throw missing();
        }
        return post;
    }

    private Role active(AuthenticatedUser actor) {
        if (actor == null) {
            throw denied();
        }
        return access.requireActiveRole(actor.id(), ACTIVE_ROLES);
    }

    private boolean canView(AuthenticatedUser actor, Role role, BlogPost post) {
        return role == Role.ADMIN || post.getAuthorUserId().equals(actor.id())
                || (post.getStatus() == BlogPostStatus.PUBLISHED
                && (post.getVisibleRoles().isEmpty() || post.getVisibleRoles().contains(role)));
    }

    private Set<Role> safeRoles(Set<Role> roles) {
        if (roles == null) {
            return Set.of();
        }
        if (roles.contains(Role.ADMIN)) {
            throw bad();
        }
        return Set.copyOf(roles);
    }

    private void requireWriter(Role role) {
        if (!WRITERS.contains(role)) {
            throw denied();
        }
    }

    private void bounds(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw bad();
        }
    }

    private static BlogPostResponse response(BlogPost post) {
        return new BlogPostResponse(post.getId(), post.getAuthorUserId(), post.getTitle(), post.getBodyHtml(),
                post.getStatus(), post.getVisibleRoles(), post.getCreatedAt(), post.getPublishedAt(), post.getVersion());
    }

    private ApiException bad() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_BLOG_REQUEST", "The blog post request is invalid.");
    }

    private ApiException conflict() {
        return new ApiException(HttpStatus.CONFLICT, "BLOG_POST_STATE_CONFLICT",
                "The requested operation is not valid for the post's current state.");
    }

    private ApiException denied() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not authorized to access this resource.");
    }

    private ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "BLOG_POST_NOT_FOUND", "The post was not found.");
    }
}
