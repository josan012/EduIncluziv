package md.eduincluziv.student.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SchoolClassRequest(
        @NotBlank @Size(max = 40) String name,
        @NotBlank @Size(max = 20) String academicYear) {
}
