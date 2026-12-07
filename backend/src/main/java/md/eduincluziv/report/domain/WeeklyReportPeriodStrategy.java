package md.eduincluziv.report.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import md.eduincluziv.report.config.ReportCalendarProperties;
import org.springframework.stereotype.Component;

@Component
public final class WeeklyReportPeriodStrategy extends AbstractReportPeriodStrategy {
    public WeeklyReportPeriodStrategy(ReportCalendarProperties calendar) { super(calendar); }
    @Override public ReportPeriod period() { return ReportPeriod.WEEKLY; }
    @Override public ReportInterval calculate(LocalDate date) {
        LocalDate start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return interval(start, start.plusDays(6), date);
    }
}
