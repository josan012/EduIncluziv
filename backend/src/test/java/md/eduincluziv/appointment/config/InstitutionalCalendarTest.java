package md.eduincluziv.appointment.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class InstitutionalCalendarTest {

    private final InstitutionalCalendar calendar = new InstitutionalCalendar("Europe/Berlin");

    @Test
    void shiftsNonexistentTimeToFirstValidInstantAfterDaylightSavingGap() {
        var resolved = calendar.resolve(LocalDateTime.of(2026, 3, 29, 2, 30));

        assertThat(resolved.atZone(ZoneId.of("Europe/Berlin")).toLocalDateTime())
                .isEqualTo(LocalDateTime.of(2026, 3, 29, 3, 0));
    }

    @Test
    void choosesEarlierOffsetForAmbiguousTimeDuringDaylightSavingOverlap() {
        var resolved = calendar.resolve(LocalDateTime.of(2026, 10, 25, 2, 30));

        assertThat(resolved).isEqualTo(java.time.Instant.parse("2026-10-25T00:30:00Z"));
        assertThat(resolved.atZone(ZoneId.of("Europe/Berlin")).getOffset().getTotalSeconds()).isEqualTo(7200);
    }

    @Test
    void localCalendarDayBoundariesFollowDaylightSavingLength() {
        InstantInterval springDay = new InstantInterval(calendar.startOfDay(LocalDate.of(2026, 3, 29)),
                calendar.startOfNextDay(LocalDate.of(2026, 3, 29)));

        assertThat(Duration.between(springDay.start(), springDay.end()).toHours()).isEqualTo(23);
    }

    @Test
    void springManagesInstitutionalCalendarAsOneSingletonBean() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.scan(InstitutionalCalendar.class.getPackageName());
            context.refresh();

            assertThat(context.getBean(InstitutionalCalendar.class))
                    .isSameAs(context.getBean(InstitutionalCalendar.class));
        }
    }

    private record InstantInterval(java.time.Instant start, java.time.Instant end) {
    }
}
