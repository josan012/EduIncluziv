package md.eduincluziv.appointment.validator;

import java.time.LocalDate;
import md.eduincluziv.appointment.domain.AppointmentScheduleDefinition;
import md.eduincluziv.appointment.domain.AppointmentSchedulePlanner;
import md.eduincluziv.common.exception.ApiException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class AppointmentRecurrenceValidator implements AppointmentValidationHandler {

    private final AppointmentSchedulePlanner planner;

    public AppointmentRecurrenceValidator(AppointmentSchedulePlanner planner) {
        this.planner = planner;
    }

    @Override
    public void validate(AppointmentValidationContext context, Runnable next) {
        LocalDate startDate = context.draft().startsAt().toLocalDate();
        LocalDate endDate = context.draft().recurrenceEndDate();
        if (endDate != null && (endDate.isBefore(startDate) || endDate.isAfter(startDate.plusYears(1)))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RECURRENCE_BOUNDARY",
                    "The weekly recurrence end date must be within one year of its first occurrence.");
        }
        try {
            context.setOccurrences(planner.plan(new AppointmentScheduleDefinition(
                    context.draft().startsAt(), context.durationSeconds(), endDate)));
        } catch (IllegalArgumentException exception) {
            String code = endDate == null ? "INVALID_APPOINTMENT_TIME" : "INVALID_RECURRENCE";
            throw new ApiException(HttpStatus.BAD_REQUEST, code,
                    "The requested appointment cannot be represented in the institutional time zone.");
        }
        next.run();
    }
}
