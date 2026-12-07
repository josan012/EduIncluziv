package md.eduincluziv.report.domain;

import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import md.eduincluziv.report.config.ReportCalendarProperties;
import org.springframework.stereotype.Component;

@Component
public final class MonthlyReportPeriodStrategy extends AbstractReportPeriodStrategy {
    public MonthlyReportPeriodStrategy(ReportCalendarProperties calendar) { super(calendar); }
    @Override public ReportPeriod period() { return ReportPeriod.MONTHLY; }
    @Override public ReportInterval calculate(LocalDate date) {
        return interval(date.withDayOfMonth(1), date.with(TemporalAdjusters.lastDayOfMonth()), date);
    }
}
