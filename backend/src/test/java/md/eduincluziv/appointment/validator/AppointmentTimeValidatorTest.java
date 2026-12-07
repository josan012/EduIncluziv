package md.eduincluziv.appointment.validator;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.UUID;
import md.eduincluziv.appointment.domain.AppointmentActivityType;
import md.eduincluziv.appointment.domain.AppointmentDraft;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import org.junit.jupiter.api.Test;

class AppointmentTimeValidatorTest {

    private final AppointmentTimeValidator validator = new AppointmentTimeValidator();
    private final AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "spec@example.org", "Spec", "hash",
            Role.PSYCHOLOGIST);

    @Test
    void rejectsEndBeforeStartAndIntervalsOverOneDay() {
        assertThatThrownBy(() -> validate(LocalDateTime.of(2026, 1, 1, 10, 0),
                LocalDateTime.of(2026, 1, 1, 9, 0))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validate(LocalDateTime.of(2026, 1, 1, 10, 0),
                LocalDateTime.of(2026, 1, 2, 10, 0, 1))).isInstanceOf(ApiException.class);
    }

    private void validate(LocalDateTime start, LocalDateTime end) {
        AppointmentDraft draft = new AppointmentDraft(null, AppointmentActivityType.PERSONAL,
                "Personal", start, end, null, null, null, null);
        validator.validate(new AppointmentValidationContext(actor, draft), () -> { });
    }
}
