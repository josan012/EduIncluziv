package md.eduincluziv.appointment.domain;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import md.eduincluziv.appointment.config.InstitutionalCalendar;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class SingleAppointmentScheduleStrategy implements AppointmentScheduleStrategy {

    @Override
    public boolean supports(AppointmentScheduleDefinition definition) {
        return !definition.recurring();
    }

    @Override
    public List<AppointmentOccurrence> generate(AppointmentScheduleDefinition definition,
                                                InstitutionalCalendar calendar) {
        LocalDateTime localStart = definition.localStart();
        LocalDateTime localEnd = localStart.plusSeconds(definition.durationSeconds());
        return List.of(occurrence(localStart, localEnd, calendar));
    }

    static AppointmentOccurrence occurrence(LocalDateTime localStart, LocalDateTime localEnd,
                                            InstitutionalCalendar calendar) {
        var start = calendar.resolve(localStart);
        var end = calendar.resolve(localEnd);
        long actualSeconds = Duration.between(start, end).getSeconds();
        if (actualSeconds <= 0 || actualSeconds > 86400) {
            throw new IllegalArgumentException("Resolved appointment duration is invalid.");
        }
        return new AppointmentOccurrence(localStart.toLocalDate(), start, end);
    }
}
