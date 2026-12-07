package md.eduincluziv.dashboard.dto;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.appointment.domain.AppointmentActivityType;

/** Deliberately omits student identity and private observations. */
public record UpcomingAppointmentSummary(UUID id, String title, AppointmentActivityType activityType,
                                         Instant startsAt, Instant endsAt, String timeZoneId, String location) { }
