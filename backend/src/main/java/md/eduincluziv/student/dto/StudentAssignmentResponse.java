package md.eduincluziv.student.dto;

import java.time.Instant;
import java.util.UUID;

public record StudentAssignmentResponse(
        UUID id, UUID specialistUserId, UUID assignedByUserId, Instant assignedAt,
        Instant revokedAt, UUID revokedByUserId) {
}
