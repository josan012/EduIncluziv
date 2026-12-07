package md.eduincluziv.student.dto;

import java.time.Instant;
import java.util.UUID;

public record SchoolClassResponse(UUID id, String name, String academicYear, Instant createdAt, Instant updatedAt) {
}
