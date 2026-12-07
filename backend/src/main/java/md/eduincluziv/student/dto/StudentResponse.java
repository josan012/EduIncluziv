package md.eduincluziv.student.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.student.domain.StudentStatus;

public record StudentResponse(
        UUID id,
        String registrationCode,
        String firstName,
        String lastName,
        LocalDate dateOfBirth,
        StudentStatus status,
        UUID schoolClassId,
        String schoolClassName,
        String academicYear,
        Instant archivedAt,
        Instant createdAt,
        Instant updatedAt,
        boolean assignedToCurrentUser) {
}
