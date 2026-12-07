package md.eduincluziv.appointment.validator;

import java.util.List;
import md.eduincluziv.appointment.domain.AppointmentDraft;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.stereotype.Component;

@Component
public class AppointmentValidationChain {

    private final List<AppointmentValidationHandler> handlers;

    public AppointmentValidationChain(List<AppointmentValidationHandler> handlers) {
        this.handlers = handlers.stream().sorted(AnnotationAwareOrderComparator.INSTANCE).toList();
    }

    public AppointmentValidationContext validate(AuthenticatedUser actor, AppointmentDraft draft) {
        AppointmentValidationContext context = new AppointmentValidationContext(actor, draft);
        invoke(0, context);
        return context;
    }

    private void invoke(int index, AppointmentValidationContext context) {
        if (index < handlers.size()) {
            handlers.get(index).validate(context, () -> invoke(index + 1, context));
        }
    }
}
