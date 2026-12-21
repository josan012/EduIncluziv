package md.eduincluziv.assessment.validator;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.entity.Assessment;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.entity.Student;
import org.junit.jupiter.api.Test;

class AssessmentValidatorTest {

    private final AssessmentValidator validator = new AssessmentValidator();

    @Test
    void stapReassessmentRequiresChronologicallyEarlierStapAssessment() {
        Student student = new Student("STU-1", "Fictional", "Student", LocalDate.of(2014, 1, 1),
                StudentStatus.CES, null, UUID.randomUUID(), Instant.parse("2026-01-01T00:00:00Z"));
        Assessment prior = new Assessment(student.getId(), UUID.randomUUID(), AssessmentType.STAP,
                LocalDate.of(2026, 1, 1), "Result", "", "", null, null,
                Instant.parse("2026-01-02T00:00:00Z"));

        validator.validate(AssessmentType.STAP_REASSESSMENT, LocalDate.of(2026, 2, 1), null, prior);
        assertThatThrownBy(() -> validator.validate(AssessmentType.STAP_REASSESSMENT,
                LocalDate.of(2025, 12, 1), null, prior)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validator.validate(AssessmentType.STAP_REASSESSMENT,
                LocalDate.of(2026, 2, 1), null, null)).isInstanceOf(ApiException.class);
    }
}
