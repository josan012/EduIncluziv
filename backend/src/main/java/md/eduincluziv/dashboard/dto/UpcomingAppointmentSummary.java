package md.eduincluziv.dashboard.dto;

import java.time.Instant;
import java.util.UUID;
import io.swagger.v3.oas.annotations.media.Schema;

/** Deliberately omits student identity and private observations. */
public record UpcomingAppointmentSummary(UUID id, String title,
                                         @Schema(allowableValues = {"PSYCHOLOGICAL_COUNSELING",
                                                 "PSYCHOPEDAGOGICAL_ACTIVITY", "COGNITIVE_STIMULATION",
                                                 "SPECIALIZED_INTERVENTION", "EDUCATIONAL_ACTIVITY",
                                                 "ASSISTED_LESSON", "PERSONAL"}) String activityType,
                                         Instant startsAt, Instant endsAt, String timeZoneId, String location) { }
