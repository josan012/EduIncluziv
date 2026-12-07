package md.eduincluziv.report.domain;

import java.time.LocalDate;
import md.eduincluziv.report.config.ReportCalendarProperties;

abstract class AbstractReportPeriodStrategy implements ReportPeriodStrategy {
    private final ReportCalendarProperties calendar;
    AbstractReportPeriodStrategy(ReportCalendarProperties calendar) { this.calendar = calendar; }
    ReportInterval interval(LocalDate start, LocalDate end, LocalDate referenceDate) {
        LocalDate academicStart = academicStart(referenceDate.getYear());
        if (referenceDate.isBefore(academicStart)) academicStart = academicStart.minusYears(1);
        int nextYear = academicStart.getYear() + 1;
        return new ReportInterval(start, end, academicStart.getYear() + "-" + nextYear);
    }
    LocalDate academicStart(int year) {
        int month = calendar.getAcademicYearStartMonth();
        int day = Math.min(calendar.getAcademicYearStartDay(), java.time.YearMonth.of(year, month).lengthOfMonth());
        return LocalDate.of(year, month, day);
    }
}
