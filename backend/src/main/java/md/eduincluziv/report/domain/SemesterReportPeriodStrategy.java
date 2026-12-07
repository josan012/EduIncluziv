package md.eduincluziv.report.domain;

import java.time.LocalDate;
import md.eduincluziv.report.config.ReportCalendarProperties;
import org.springframework.stereotype.Component;

@Component
public final class SemesterReportPeriodStrategy extends AbstractReportPeriodStrategy {
    public SemesterReportPeriodStrategy(ReportCalendarProperties calendar) { super(calendar); }
    @Override public ReportPeriod period() { return ReportPeriod.SEMESTER; }
    @Override public ReportInterval calculate(LocalDate date) {
        LocalDate yearStart = academicStart(date.getYear());
        if (date.isBefore(yearStart)) yearStart = yearStart.minusYears(1);
        LocalDate semesterStart = date.isBefore(yearStart.plusMonths(6)) ? yearStart : yearStart.plusMonths(6);
        return interval(semesterStart, semesterStart.plusMonths(6).minusDays(1), date);
    }
}
