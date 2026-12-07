package md.eduincluziv.appointment.validator;

import md.eduincluziv.appointment.domain.AppointmentOccurrence;
import md.eduincluziv.appointment.domain.AppointmentStatus;
import md.eduincluziv.appointment.infrastructure.PostgresAppointmentConflictLock;
import md.eduincluziv.appointment.repository.AppointmentRepository;
import md.eduincluziv.common.exception.ApiException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@Order(4)
public class AppointmentConflictValidator implements AppointmentValidationHandler {

    private final AppointmentRepository appointments;
    private final PostgresAppointmentConflictLock conflictLock;

    public AppointmentConflictValidator(AppointmentRepository appointments,
                                        PostgresAppointmentConflictLock conflictLock) {
        this.appointments = appointments;
        this.conflictLock = conflictLock;
    }

    @Override
    public void validate(AppointmentValidationContext context, Runnable next) {
        conflictLock.lockSpecialistSchedule(context.actor().id());
        for (AppointmentOccurrence occurrence : context.occurrences()) {
            boolean conflict = context.draft().excludedAppointmentId() == null
                    ? appointments.existsScheduledOverlap(context.actor().id(), occurrence.startsAt(),
                            occurrence.endsAt(), AppointmentStatus.SCHEDULED)
                    : appointments.existsScheduledOverlapExcluding(context.actor().id(), occurrence.startsAt(),
                            occurrence.endsAt(), context.draft().excludedAppointmentId(), AppointmentStatus.SCHEDULED);
            if (conflict) {
                throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_CONFLICT",
                        "The requested appointment conflicts with the specialist's schedule.");
            }
        }
        for (int i = 0; i < context.occurrences().size(); i++) {
            for (int j = i + 1; j < context.occurrences().size(); j++) {
                AppointmentOccurrence first = context.occurrences().get(i);
                AppointmentOccurrence second = context.occurrences().get(j);
                if (first.startsAt().isBefore(second.endsAt()) && first.endsAt().isAfter(second.startsAt())) {
                    throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_CONFLICT",
                            "The recurring appointments overlap each other.");
                }
            }
        }
        next.run();
    }
}
