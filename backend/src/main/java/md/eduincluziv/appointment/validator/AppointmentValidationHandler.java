package md.eduincluziv.appointment.validator;

public interface AppointmentValidationHandler {

    void validate(AppointmentValidationContext context, Runnable next);
}
