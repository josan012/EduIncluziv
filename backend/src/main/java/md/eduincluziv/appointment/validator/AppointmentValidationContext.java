package md.eduincluziv.appointment.validator;

import java.util.List;
import md.eduincluziv.appointment.domain.AppointmentDraft;
import md.eduincluziv.appointment.domain.AppointmentOccurrence;
import md.eduincluziv.security.AuthenticatedUser;

public final class AppointmentValidationContext {

    private final AuthenticatedUser actor;
    private final AppointmentDraft draft;
    private List<AppointmentOccurrence> occurrences = List.of();
    private long durationSeconds;

    public AppointmentValidationContext(AuthenticatedUser actor, AppointmentDraft draft) {
        this.actor = actor;
        this.draft = draft;
    }

    public AuthenticatedUser actor() { return actor; }
    public AppointmentDraft draft() { return draft; }
    public List<AppointmentOccurrence> occurrences() { return occurrences; }
    public void setOccurrences(List<AppointmentOccurrence> occurrences) { this.occurrences = List.copyOf(occurrences); }
    public long durationSeconds() { return durationSeconds; }
    public void setDurationSeconds(long durationSeconds) { this.durationSeconds = durationSeconds; }
}
