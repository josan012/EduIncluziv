package md.eduincluziv.assessment.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.assessment.domain.AssessmentType;

public record AssessmentResponse(
        UUID id,
        UUID studentId,
        UUID responsibleSpecialistId,
        AssessmentType assessmentType,
        LocalDate assessmentDate,
        String results,
        String professionalObservations,
        String recommendations,
        UUID previousAssessmentId,
        LocalDate nextAssessmentDate,
        Instant archivedAt,
        Instant createdAt,
        Instant updatedAt,
        long version) {
}
