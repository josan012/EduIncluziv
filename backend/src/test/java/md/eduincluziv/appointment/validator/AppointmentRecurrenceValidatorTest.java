package md.eduincluziv.appointment.validator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.appointment.config.InstitutionalCalendar;
import md.eduincluziv.appointment.domain.AppointmentActivityType;
import md.eduincluziv.appointment.domain.AppointmentDraft;
import md.eduincluziv.appointment.domain.AppointmentSchedulePlanner;
import md.eduincluziv.appointment.domain.SingleAppointmentScheduleStrategy;
import md.eduincluziv.appointment.domain.WeeklyAppointmentScheduleStrategy;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import org.junit.jupiter.api.Test;

class AppointmentRecurrenceValidatorTest {

    private final InstitutionalCalendar calendar = new InstitutionalCalendar("Europe/Chisinau");
    private final AppointmentSchedulePlanner planner = new AppointmentSchedulePlanner(
            List.of(new SingleAppointmentScheduleStrategy(), new WeeklyAppointmentScheduleStrategy()), calendar);
    private final AppointmentRecurrenceValidator validator = new AppointmentRecurrenceValidator(planner);
    private final AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "specialist@example.org",
            "Specialist", "hash", Role.PSYCHOLOGIST);

    @Test
    void requiresRecurrenceEndBoundaryWithinOneYearAndExpandsInclusiveWeeks() {
        LocalDate startDate = LocalDate.of(2026, 1, 1);
        AppointmentValidationContext context = context(startDate, startDate.plusWeeks(2));
        validator.validate(context, () -> { });

        assertThat(context.occurrences()).hasSize(3);
        assertThat(context.occurrences().getFirst().localDate()).isEqualTo(startDate);
        assertThat(context.occurrences().getLast().localDate()).isEqualTo(startDate.plusWeeks(2));
        assertThatThrownBy(() -> validator.validate(context(startDate, startDate.plusYears(1).plusDays(1)), () -> { }))
                .isInstanceOf(ApiException.class);
    }

    private AppointmentValidationContext context(LocalDate startDate, LocalDate endDate) {
        LocalDateTime start = startDate.atTime(9, 0);
        AppointmentDraft draft = new AppointmentDraft(null, AppointmentActivityType.PERSONAL, "Personal",
                start, start.plusMinutes(30), null, null, endDate, null);
        AppointmentValidationContext context = new AppointmentValidationContext(actor, draft);
        context.setDurationSeconds(1800);
        return context;
    }
}
