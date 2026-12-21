package md.eduincluziv.appointment.api;

import java.time.Instant;
import java.util.UUID;

public record UpcomingAppointmentSummary(UUID id, String title, String activityType,
                                         Instant startsAt, Instant endsAt, String timeZoneId, String location) {
}
