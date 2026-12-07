package md.eduincluziv.educationplan.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record UpdateObjectiveRequest(@NotBlank @Size(max = 200) String title,
                                     @Size(max = 10000) String description,
                                     @Min(0) int displayOrder,
                                     LocalDate dueDate,
                                     @NotNull @PositiveOrZero Long version) { }
