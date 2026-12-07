package md.eduincluziv.appointment.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record AppointmentScheduleDefinition(LocalDateTime localStart, long durationSeconds, LocalDate recurrenceEndDate) {
    public boolean recurring() {
        return recurrenceEndDate != null;
    }
}
