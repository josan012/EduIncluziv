package md.eduincluziv.appointment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.UUID;
import md.eduincluziv.appointment.domain.AppointmentActivityType;

public record UpdateAppointmentRequest(
        UUID studentId,
        @NotNull AppointmentActivityType activityType,
        @NotBlank @Size(max = 200) String title,
        @NotNull LocalDateTime startsAt,
        @NotNull LocalDateTime endsAt,
        @Size(max = 200) String location,
        @Size(max = 50000) String observations,
        @NotNull @PositiveOrZero Long version) {
}
