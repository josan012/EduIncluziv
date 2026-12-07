package md.eduincluziv.audit.dto;

import java.time.Instant;
import java.util.UUID;

public record AuditEventResponse(UUID id, UUID actorUserId, String actorDisplayName, String action, String resourceType,
                                 String resourceId, String outcome, Instant occurredAt) { }
