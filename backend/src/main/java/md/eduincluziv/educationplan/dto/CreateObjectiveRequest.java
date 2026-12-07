package md.eduincluziv.educationplan.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.educationplan.domain.ObjectiveKind;

public record CreateObjectiveRequest(UUID parentObjectiveId,
                                     @NotNull ObjectiveKind kind,
                                     @NotBlank @Size(max = 200) String title,
                                     @Size(max = 10000) String description,
                                     @Min(0) int displayOrder,
                                     LocalDate dueDate) { }
