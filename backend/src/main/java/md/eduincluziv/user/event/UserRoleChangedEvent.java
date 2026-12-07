package md.eduincluziv.user.event;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.common.event.DomainEvent;

public record UserRoleChangedEvent(UUID eventId, UUID actorId, UUID targetUserId, Role role, Instant occurredAt)
        implements DomainEvent { }
