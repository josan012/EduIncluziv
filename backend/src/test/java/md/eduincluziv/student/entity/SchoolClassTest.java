package md.eduincluziv.student.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class SchoolClassTest {

    @Test
    void archivesTheClassAndPreventsFurtherChanges() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        SchoolClass schoolClass = new SchoolClass(" VII A ", "2025-2026", now);

        schoolClass.archive(now.plusSeconds(60));

        assertEquals("VII A", schoolClass.getName());
        assertThrows(IllegalStateException.class, () -> schoolClass.update("VII B", "2025-2026", now));
    }
}
