package md.eduincluziv.blog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.blog.entity.BlogPost;
import md.eduincluziv.blog.domain.BlogContentSanitizer;
import md.eduincluziv.blog.repository.BlogPostRepository;
import md.eduincluziv.common.event.AfterCommitEventPublisher;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class BlogPostLifecycleErrorTest {

    @Test
    void repeatedArchiveReturnsConflictWithoutWritingAudit() {
        BlogPostRepository posts = mock(BlogPostRepository.class);
        UserAccessService access = mock(UserAccessService.class);
        AuditService audit = mock(AuditService.class);
        AfterCommitEventPublisher events = mock(AfterCommitEventPublisher.class);
        UUID actorId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(actorId, "author@example.org", "Author", "", Role.ADMIN);
        BlogPost post = new BlogPost(actorId, "Title", "<p>Text</p>", Set.of(), Instant.now());
        post.archive(Instant.now());
        when(access.requireActiveRole(actorId, Set.copyOf(java.util.EnumSet.allOf(Role.class))))
                .thenReturn(Role.ADMIN);
        when(posts.findById(postId)).thenReturn(Optional.of(post));
        BlogPostService service = new BlogPostService(posts, access, mock(BlogContentSanitizer.class),
                Clock.systemUTC(), events, audit);

        assertThatThrownBy(() -> service.archive(actor, postId))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> {
                    ApiException apiError = (ApiException) error;
                    assertThat(apiError.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(apiError.getCode()).isEqualTo("BLOG_POST_STATE_CONFLICT");
                });

        verify(posts).findById(postId);
        verifyNoInteractions(audit, events);
    }

    @Test
    void publishingNonDraftReturnsConflict() {
        BlogPostRepository posts = mock(BlogPostRepository.class);
        UserAccessService access = mock(UserAccessService.class);
        UUID actorId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(actorId, "author@example.org", "Author", "", Role.ADMIN);
        BlogPost post = new BlogPost(actorId, "Title", "<p>Text</p>", Set.of(), Instant.now());
        post.publish(Instant.now());
        when(access.requireActiveRole(actorId, Set.copyOf(java.util.EnumSet.allOf(Role.class))))
                .thenReturn(Role.ADMIN);
        when(posts.findById(postId)).thenReturn(Optional.of(post));
        AuditService audit = mock(AuditService.class);
        AfterCommitEventPublisher events = mock(AfterCommitEventPublisher.class);
        BlogPostService service = new BlogPostService(posts, access, mock(BlogContentSanitizer.class),
                Clock.systemUTC(), events, audit);

        assertThatThrownBy(() -> service.publish(actor, postId))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

        verifyNoInteractions(audit, events);
    }
}
