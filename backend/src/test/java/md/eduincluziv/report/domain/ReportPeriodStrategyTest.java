package md.eduincluziv.report.domain;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.LocalDate;
import java.util.List;
import md.eduincluziv.report.config.ReportCalendarProperties;
import org.junit.jupiter.api.Test;

class ReportPeriodStrategyTest {
    private final ReportCalendarProperties calendar = new ReportCalendarProperties();
    @Test void weeklyPeriodUsesMondayThroughSunday() {
        var interval = new WeeklyReportPeriodStrategy(calendar).calculate(LocalDate.of(2024, 1, 3));
        assertThat(interval.startDate()).isEqualTo(LocalDate.of(2024, 1, 1));
        assertThat(interval.endDate()).isEqualTo(LocalDate.of(2024, 1, 7));
    }
    @Test void weekCrossingAcademicYearBoundaryUsesReferenceDateYear() {
        var interval = new WeeklyReportPeriodStrategy(calendar).calculate(LocalDate.of(2024, 9, 1));
        assertThat(interval.startDate()).isEqualTo(LocalDate.of(2024, 8, 26));
        assertThat(interval.endDate()).isEqualTo(LocalDate.of(2024, 9, 1));
        assertThat(interval.academicYear()).isEqualTo("2024-2025");
    }
    @Test void monthlyPeriodHandlesLeapFebruary() {
        var interval = new MonthlyReportPeriodStrategy(calendar).calculate(LocalDate.of(2024, 2, 29));
        assertThat(interval.startDate()).isEqualTo(LocalDate.of(2024, 2, 1));
        assertThat(interval.endDate()).isEqualTo(LocalDate.of(2024, 2, 29));
    }
    @Test void semesterAndAnnualUseConfiguredAcademicYear() {
        var semester = new SemesterReportPeriodStrategy(calendar).calculate(LocalDate.of(2025, 2, 10));
        var annual = new AnnualReportPeriodStrategy(calendar).calculate(LocalDate.of(2025, 2, 10));
        assertThat(semester.startDate()).isEqualTo(LocalDate.of(2024, 9, 1));
        assertThat(semester.endDate()).isEqualTo(LocalDate.of(2025, 2, 28));
        assertThat(semester.academicYear()).isEqualTo("2024-2025");
        assertThat(annual.startDate()).isEqualTo(LocalDate.of(2024, 9, 1));
        assertThat(annual.endDate()).isEqualTo(LocalDate.of(2025, 8, 31));
    }
    @Test void secondSemesterAndAcademicYearBoundaryAreInclusiveAndNonOverlapping() {
        var strategy = new SemesterReportPeriodStrategy(calendar);
        var first = strategy.calculate(LocalDate.of(2025, 2, 28));
        var second = strategy.calculate(LocalDate.of(2025, 3, 1));
        var nextYear = strategy.calculate(LocalDate.of(2025, 9, 1));

        assertThat(first.startDate()).isEqualTo(LocalDate.of(2024, 9, 1));
        assertThat(first.endDate()).isEqualTo(LocalDate.of(2025, 2, 28));
        assertThat(second.startDate()).isEqualTo(LocalDate.of(2025, 3, 1));
        assertThat(second.endDate()).isEqualTo(LocalDate.of(2025, 8, 31));
        assertThat(nextYear.startDate()).isEqualTo(LocalDate.of(2025, 9, 1));
        assertThat(nextYear.academicYear()).isEqualTo("2025-2026");
    }
    @Test void strategiesAreRegisteredOnceForEveryPeriod() {
        var registry = new ReportPeriodStrategyRegistry(List.of(new WeeklyReportPeriodStrategy(calendar),
                new MonthlyReportPeriodStrategy(calendar), new SemesterReportPeriodStrategy(calendar),
                new AnnualReportPeriodStrategy(calendar)));
        assertThat(registry.calculate(ReportPeriod.ANNUAL, LocalDate.of(2024, 3, 1)).academicYear())
                .isEqualTo("2023-2024");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new ReportPeriodStrategyRegistry(List.of(
                new WeeklyReportPeriodStrategy(calendar), new WeeklyReportPeriodStrategy(calendar),
                new MonthlyReportPeriodStrategy(calendar), new SemesterReportPeriodStrategy(calendar),
                new AnnualReportPeriodStrategy(calendar)))).isInstanceOf(IllegalStateException.class);
    }
    @Test void configuredLeapDayAcademicStartClampsInNonLeapYears() {
        calendar.setAcademicYearStartMonth(2); calendar.setAcademicYearStartDay(29);
        var interval = new AnnualReportPeriodStrategy(calendar).calculate(LocalDate.of(2025, 3, 1));
        assertThat(interval.startDate()).isEqualTo(LocalDate.of(2025, 2, 28));
    }
}
