package md.eduincluziv.appointment.validator;

import md.eduincluziv.student.api.StudentAccessQuery;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(3)
public class AppointmentAccessValidator implements AppointmentValidationHandler {

    private final StudentAccessQuery accessPolicy;

    public AppointmentAccessValidator(StudentAccessQuery accessPolicy) {
        this.accessPolicy = accessPolicy;
    }

    @Override
    public void validate(AppointmentValidationContext context, Runnable next) {
        accessPolicy.requireProfessional(context.actor());
        if (context.draft().studentId() != null) {
            accessPolicy.requireAssignedStudentForMutation(context.actor(), context.draft().studentId());
        }
        next.run();
    }
}
