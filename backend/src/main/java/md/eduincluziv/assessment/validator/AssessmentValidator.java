package md.eduincluziv.assessment.validator;

import java.time.LocalDate;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.entity.Assessment;
import md.eduincluziv.common.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class AssessmentValidator {

    public void validate(AssessmentType type, LocalDate assessmentDate, LocalDate nextAssessmentDate,
                         Assessment previousAssessment) {
        if (type == null || assessmentDate == null) {
            throw invalid("Assessment type and date are required.");
        }
        if (nextAssessmentDate != null && !nextAssessmentDate.isAfter(assessmentDate)) {
            throw invalid("The next assessment date must be after the assessment date.");
        }
        if (previousAssessment != null && !previousAssessment.getAssessmentDate().isBefore(assessmentDate)) {
            throw invalid("A reassessment must follow its referenced assessment date.");
        }
        if (type == AssessmentType.STAP_REASSESSMENT) {
            if (previousAssessment == null || (previousAssessment.getAssessmentType() != AssessmentType.STAP
                    && previousAssessment.getAssessmentType() != AssessmentType.STAP_REASSESSMENT)) {
                throw invalid("A STAP reassessment must reference a previous STAP assessment.");
            }
        }
    }

    private ApiException invalid(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSESSMENT", detail);
    }
}
