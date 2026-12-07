package md.eduincluziv.educationplan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CreateProgressEntryRequest(@NotNull LocalDate observedOn,
                                         @NotBlank @Size(max = 50000) String observation,
                                         @Size(max = 10000) String evidenceDescription) { }
