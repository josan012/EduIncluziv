package md.eduincluziv.appointment.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import md.eduincluziv.appointment.config.InstitutionalCalendar;
import org.junit.jupiter.api.Test;

class AppointmentScheduleStrategyTest {

    private final InstitutionalCalendar calendar = new InstitutionalCalendar("Europe/Berlin");
    private final SingleAppointmentScheduleStrategy single = new SingleAppointmentScheduleStrategy();
    private final WeeklyAppointmentScheduleStrategy weekly = new WeeklyAppointmentScheduleStrategy();

    @Test
    void singleStrategyProducesOneInstitutionalZoneOccurrence() {
        var definition = new AppointmentScheduleDefinition(
                LocalDateTime.of(2026, 4, 1, 9, 0), 3600, null);

        List<AppointmentOccurrence> result = single.generate(definition, calendar);

        assertThat(single.supports(definition)).isTrue();
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().startsAt().atZone(ZoneId.of("Europe/Berlin")).toLocalTime())
                .isEqualTo(java.time.LocalTime.of(9, 0));
    }

    @Test
    void weeklyStrategyPreservesWallClockTimeAcrossSpringTransition() {
        var definition = new AppointmentScheduleDefinition(
                LocalDateTime.of(2026, 3, 22, 9, 0), 3600, LocalDate.of(2026, 4, 5));

        List<AppointmentOccurrence> result = weekly.generate(definition, calendar);

        assertThat(weekly.supports(definition)).isTrue();
        assertThat(result).hasSize(3);
        assertThat(result).allSatisfy(occurrence -> assertThat(occurrence.startsAt()
                .atZone(ZoneId.of("Europe/Berlin")).toLocalTime()).isEqualTo(java.time.LocalTime.of(9, 0)));
        assertThat(Duration.between(result.get(0).startsAt(), result.get(1).startsAt()).toHours()).isEqualTo(167);
    }

    @Test
    void weeklyStrategyPreservesWallClockTimeAcrossAutumnOverlap() {
        var definition = new AppointmentScheduleDefinition(
                LocalDateTime.of(2026, 10, 18, 9, 0), 3600, LocalDate.of(2026, 11, 1));

        List<AppointmentOccurrence> result = weekly.generate(definition, calendar);

        assertThat(result).hasSize(3);
        assertThat(result).allSatisfy(occurrence -> assertThat(occurrence.startsAt()
                .atZone(ZoneId.of("Europe/Berlin")).toLocalTime()).isEqualTo(java.time.LocalTime.of(9, 0)));
        assertThat(Duration.between(result.get(0).startsAt(), result.get(1).startsAt()).toHours()).isEqualTo(169);
    }

    @Test
    void weeklyStrategyCapsExpansionAtFiftyThreeOccurrences() {
        var definition = new AppointmentScheduleDefinition(
                LocalDateTime.of(2026, 1, 1, 9, 0), 1800, LocalDate.of(2027, 1, 1));

        assertThat(weekly.generate(definition, calendar)).hasSize(53);
    }
}
