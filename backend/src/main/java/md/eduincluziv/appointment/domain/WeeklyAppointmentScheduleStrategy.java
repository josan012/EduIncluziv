package md.eduincluziv.appointment.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import md.eduincluziv.appointment.config.InstitutionalCalendar;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class WeeklyAppointmentScheduleStrategy implements AppointmentScheduleStrategy {

    public static final int MAX_OCCURRENCES = 53;

    @Override
    public boolean supports(AppointmentScheduleDefinition definition) {
        return definition.recurring();
    }

    @Override
    public List<AppointmentOccurrence> generate(AppointmentScheduleDefinition definition,
                                                InstitutionalCalendar calendar) {
        List<AppointmentOccurrence> occurrences = new ArrayList<>();
        for (LocalDate date = definition.localStart().toLocalDate();
             !date.isAfter(definition.recurrenceEndDate()); date = date.plusWeeks(1)) {
            if (occurrences.size() == MAX_OCCURRENCES) {
                throw new IllegalArgumentException("The recurring schedule exceeds the occurrence limit.");
            }
            LocalDateTime localStart = LocalDateTime.of(date, definition.localStart().toLocalTime());
            occurrences.add(SingleAppointmentScheduleStrategy.occurrence(
                    localStart, localStart.plusSeconds(definition.durationSeconds()), calendar));
        }
        return List.copyOf(occurrences);
    }
}
