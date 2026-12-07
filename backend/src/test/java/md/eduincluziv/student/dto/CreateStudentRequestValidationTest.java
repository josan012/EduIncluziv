package md.eduincluziv.student.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import md.eduincluziv.student.domain.StudentStatus;
import org.junit.jupiter.api.Test;

class CreateStudentRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void requiresDateOfBirthAndStatusConsistentlyWithPersistence() {
        var request = new CreateStudentRequest("FICTIONAL-001", "Ana", "Exemplu", null, null, null);

        Set<String> invalidFields = validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());

        assertEquals(Set.of("dateOfBirth", "status"), invalidFields);
    }

    @Test
    void acceptsSupportedStudentStatusAndPastDate() {
        var request = new CreateStudentRequest("FICTIONAL-001", "Ana", "Exemplu",
                java.time.LocalDate.of(2015, 4, 12), StudentStatus.AT_RISK, null);

        assertTrue(validator.validate(request).isEmpty());
    }
}
