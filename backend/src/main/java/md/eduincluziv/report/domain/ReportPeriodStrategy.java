package md.eduincluziv.report.domain;

import java.time.LocalDate;

public interface ReportPeriodStrategy {
    ReportPeriod period();
    ReportInterval calculate(LocalDate referenceDate);
}
