package md.eduincluziv.appointment.domain;

import java.time.Instant;
import java.time.LocalDate;

public record AppointmentOccurrence(LocalDate localDate, Instant startsAt, Instant endsAt) {
}
