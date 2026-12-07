package md.eduincluziv.appointment.domain;

import java.util.List;
import md.eduincluziv.appointment.config.InstitutionalCalendar;
import org.springframework.stereotype.Component;

@Component
public class AppointmentSchedulePlanner {

    private final List<AppointmentScheduleStrategy> strategies;
    private final InstitutionalCalendar calendar;

    public AppointmentSchedulePlanner(List<AppointmentScheduleStrategy> strategies,
                                      InstitutionalCalendar calendar) {
        this.strategies = List.copyOf(strategies);
        this.calendar = calendar;
    }

    public List<AppointmentOccurrence> plan(AppointmentScheduleDefinition definition) {
        return strategies.stream()
                .filter(strategy -> strategy.supports(definition))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No appointment schedule strategy supports the request."))
                .generate(definition, calendar);
    }
}
