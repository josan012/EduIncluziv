package md.eduincluziv.educationplan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import md.eduincluziv.educationplan.domain.EducationPlanType;

public record UpdateEducationPlanRequest(
        @NotNull EducationPlanType planType,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 50000) String description,
        @NotBlank @Pattern(regexp = "^[0-9]{4}-[0-9]{4}$") String academicYear,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @NotNull @PositiveOrZero Long version) { }
