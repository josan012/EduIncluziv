package md.eduincluziv.appointment.validator;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.appointment.domain.AppointmentActivityType;
import md.eduincluziv.appointment.domain.AppointmentDraft;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import org.junit.jupiter.api.Test;
import org.springframework.core.Ordered;

class AppointmentValidationChainTest {

    @Test
    void invokesHandlersByExplicitOrderRatherThanInjectionOrder() {
        List<Integer> invocations = new ArrayList<>();
        AppointmentValidationChain chain = new AppointmentValidationChain(List.of(
                new OrderedHandler(4, invocations), new OrderedHandler(1, invocations),
                new OrderedHandler(3, invocations), new OrderedHandler(2, invocations)));
        AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "specialist@example.org", "Specialist",
                "hash", Role.PSYCHOLOGIST);
        AppointmentDraft draft = new AppointmentDraft(null, AppointmentActivityType.PERSONAL, "Personal",
                LocalDateTime.of(2026, 1, 1, 9, 0), LocalDateTime.of(2026, 1, 1, 10, 0),
                null, null, null, null);

        chain.validate(actor, draft);

        assertThat(invocations).containsExactly(1, 2, 3, 4);
    }

    private static final class OrderedHandler implements AppointmentValidationHandler, Ordered {
        private final int order;
        private final List<Integer> invocations;

        private OrderedHandler(int order, List<Integer> invocations) {
            this.order = order;
            this.invocations = invocations;
        }

        @Override
        public void validate(AppointmentValidationContext context, Runnable next) {
            invocations.add(order);
            next.run();
        }

        @Override
        public int getOrder() {
            return order;
        }
    }
}
