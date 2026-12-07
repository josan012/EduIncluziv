package md.eduincluziv.appointment.mapper;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import md.eduincluziv.appointment.dto.AppointmentResponse;
import md.eduincluziv.appointment.entity.Appointment;
import org.springframework.stereotype.Component;

@Component
public class AppointmentMapper {

    public AppointmentResponse toResponse(Appointment appointment) {
        ZoneId zone = ZoneId.of(appointment.getTimeZoneId());
        return new AppointmentResponse(appointment.getId(), appointment.getResponsibleSpecialistId(),
                appointment.getStudent() == null ? null : appointment.getStudent().getId(),
                appointment.getRecurrenceRule() == null ? null : appointment.getRecurrenceRule().getId(),
                appointment.getActivityType(), appointment.getTitle(),
                OffsetDateTime.ofInstant(appointment.getStartsAt(), zone),
                OffsetDateTime.ofInstant(appointment.getEndsAt(), zone), appointment.getTimeZoneId(),
                appointment.getLocation(), appointment.getObservations(), appointment.getStatus(),
                appointment.getCreatedAt(), appointment.getUpdatedAt(), appointment.getVersion());
    }
}
