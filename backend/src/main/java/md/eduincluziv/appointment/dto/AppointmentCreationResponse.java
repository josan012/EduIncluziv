package md.eduincluziv.appointment.dto;

import java.util.UUID;

public record AppointmentCreationResponse(
        AppointmentResponse firstAppointment,
        UUID recurrenceRuleId,
        int occurrencesCreated) {
}
