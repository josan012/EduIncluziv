package md.eduincluziv.appointment.domain;

import java.util.List;
import md.eduincluziv.appointment.config.InstitutionalCalendar;

public interface AppointmentScheduleStrategy {

    boolean supports(AppointmentScheduleDefinition definition);

    List<AppointmentOccurrence> generate(AppointmentScheduleDefinition definition, InstitutionalCalendar calendar);
}
