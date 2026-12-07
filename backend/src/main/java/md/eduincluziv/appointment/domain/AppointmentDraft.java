package md.eduincluziv.appointment.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record AppointmentDraft(
        UUID studentId,
        AppointmentActivityType activityType,
        String title,
        LocalDateTime startsAt,
        LocalDateTime endsAt,
        String location,
        String observations,
        LocalDate recurrenceEndDate,
        UUID excludedAppointmentId) {
}
