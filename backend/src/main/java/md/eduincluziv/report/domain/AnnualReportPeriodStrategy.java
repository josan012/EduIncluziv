package md.eduincluziv.report.domain;

import java.time.LocalDate;
import md.eduincluziv.report.config.ReportCalendarProperties;
import org.springframework.stereotype.Component;

@Component
public final class AnnualReportPeriodStrategy extends AbstractReportPeriodStrategy {
    public AnnualReportPeriodStrategy(ReportCalendarProperties calendar) { super(calendar); }
    @Override public ReportPeriod period() { return ReportPeriod.ANNUAL; }
    @Override public ReportInterval calculate(LocalDate date) {
        LocalDate start = academicStart(date.getYear());
        if (date.isBefore(start)) start = start.minusYears(1);
        return interval(start, start.plusYears(1).minusDays(1), date);
    }
}
