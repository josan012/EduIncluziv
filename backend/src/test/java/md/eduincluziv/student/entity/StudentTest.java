package md.eduincluziv.student.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.student.domain.StudentStatus;
import org.junit.jupiter.api.Test;

class StudentTest {

    @Test
    void normalizesRegistrationCodeAndArchivesWithoutDeletingTheRecord() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Student student = new Student(" reg-001 ", " Ana ", " Popescu ", LocalDate.of(2015, 5, 1),
                StudentStatus.CES, null, UUID.randomUUID(), now);

        student.archive(UUID.randomUUID(), now.plusSeconds(60));

        assertEquals("REG-001", student.getRegistrationCode());
        assertEquals("Ana", student.getFirstName());
        assertEquals("Popescu", student.getLastName());
        assertNotNull(student.getArchivedAt());
        assertNotNull(student.getArchivedByUserId());
        assertThrows(IllegalStateException.class,
                () -> student.update("Ana", "Popescu", LocalDate.of(2015, 5, 1), StudentStatus.CES, null, now));
    }
}
