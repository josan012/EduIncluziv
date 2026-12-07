package md.eduincluziv.user.event;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.common.event.DomainEvent;

public record UserSuspendedEvent(UUID eventId, UUID actorId, UUID targetUserId, Instant occurredAt) implements DomainEvent { }
