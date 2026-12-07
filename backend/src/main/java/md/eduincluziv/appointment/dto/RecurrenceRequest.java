package md.eduincluziv.appointment.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record RecurrenceRequest(@NotNull LocalDate endDate) {
}
