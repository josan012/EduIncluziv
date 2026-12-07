package md.eduincluziv.report.event;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.common.event.DomainEvent;

public record ReportGeneratedEvent(UUID reportId, UUID generatedByUserId, Instant generatedAt) implements DomainEvent { }
