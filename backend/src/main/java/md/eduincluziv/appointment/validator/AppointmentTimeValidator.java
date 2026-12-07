package md.eduincluziv.appointment.validator;

import java.time.Duration;
import java.time.LocalDateTime;
import md.eduincluziv.common.exception.ApiException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class AppointmentTimeValidator implements AppointmentValidationHandler {

    @Override
    public void validate(AppointmentValidationContext context, Runnable next) {
        LocalDateTime start = context.draft().startsAt();
        LocalDateTime end = context.draft().endsAt();
        if (start == null || end == null || start.getNano() != 0 || end.getNano() != 0 || !end.isAfter(start)) {
            throw invalid("Appointment start and end must be valid whole-second local times, with end after start.");
        }
        long durationSeconds = Duration.between(start, end).getSeconds();
        if (durationSeconds > 86400) {
            throw invalid("Appointment duration cannot exceed 24 hours.");
        }
        context.setDurationSeconds(durationSeconds);
        next.run();
    }

    private ApiException invalid(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_APPOINTMENT_TIME", detail);
    }
}
