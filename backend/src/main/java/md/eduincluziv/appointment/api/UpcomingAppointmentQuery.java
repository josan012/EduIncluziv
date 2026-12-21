package md.eduincluziv.appointment.api;

import java.time.Instant;
import java.util.List;
import md.eduincluziv.common.security.ActorIdentity;

/** Owner query for the existing bounded professional dashboard appointment section. */
public interface UpcomingAppointmentQuery {
    List<UpcomingAppointmentSummary> findUpcomingFor(ActorIdentity actor, Instant fromInstant, int limit);
}
