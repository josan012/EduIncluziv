package md.eduincluziv.appointment.dto;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import md.eduincluziv.appointment.domain.AppointmentActivityType;
import md.eduincluziv.appointment.domain.AppointmentStatus;

public record AppointmentResponse(
        UUID id,
        UUID responsibleSpecialistId,
        UUID studentId,
        UUID recurrenceRuleId,
        AppointmentActivityType activityType,
        String title,
        OffsetDateTime startsAt,
        OffsetDateTime endsAt,
        String timeZoneId,
        String location,
        String observations,
        AppointmentStatus status,
        Instant createdAt,
        Instant updatedAt,
        long version) {
}
