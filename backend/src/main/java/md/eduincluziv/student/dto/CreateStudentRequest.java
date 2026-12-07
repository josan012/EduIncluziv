package md.eduincluziv.student.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.student.domain.StudentStatus;

public record CreateStudentRequest(
        @NotBlank @Size(max = 64) String registrationCode,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotNull @PastOrPresent LocalDate dateOfBirth,
        @NotNull StudentStatus status,
        UUID schoolClassId) {
}
