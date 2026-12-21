package md.eduincluziv.appointment.validator;

import java.util.List;
import md.eduincluziv.appointment.domain.AppointmentDraft;
import md.eduincluziv.appointment.domain.AppointmentOccurrence;
import md.eduincluziv.common.security.ActorIdentity;

public final class AppointmentValidationContext {

    private final ActorIdentity actor;
    private final AppointmentDraft draft;
    private List<AppointmentOccurrence> occurrences = List.of();
    private long durationSeconds;

    public AppointmentValidationContext(ActorIdentity actor, AppointmentDraft draft) {
        this.actor = actor;
        this.draft = draft;
    }

    public ActorIdentity actor() { return actor; }
    public AppointmentDraft draft() { return draft; }
    public List<AppointmentOccurrence> occurrences() { return occurrences; }
    public void setOccurrences(List<AppointmentOccurrence> occurrences) { this.occurrences = List.copyOf(occurrences); }
    public long durationSeconds() { return durationSeconds; }
    public void setDurationSeconds(long durationSeconds) { this.durationSeconds = durationSeconds; }
}
