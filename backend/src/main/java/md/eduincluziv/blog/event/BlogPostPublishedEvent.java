package md.eduincluziv.blog.event;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.common.event.DomainEvent;

public record BlogPostPublishedEvent(UUID eventId, UUID postId, UUID publishedByUserId, Instant publishedAt)
        implements DomainEvent { }
