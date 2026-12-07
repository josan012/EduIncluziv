package md.eduincluziv.assessment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.assessment.domain.AssessmentType;

public record CreateAssessmentRequest(
        @NotNull UUID studentId,
        @NotNull AssessmentType assessmentType,
        @NotNull @PastOrPresent LocalDate assessmentDate,
        @NotBlank @Size(max = 50000) String results,
        @Size(max = 50000) String professionalObservations,
        @Size(max = 50000) String recommendations,
        UUID previousAssessmentId,
        LocalDate nextAssessmentDate) {
}
