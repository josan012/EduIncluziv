package md.eduincluziv.report.domain;

import java.time.LocalDate;

public record ReportInterval(LocalDate startDate, LocalDate endDate, String academicYear) {
    public ReportInterval {
        if (startDate == null || endDate == null || endDate.isBefore(startDate))
            throw new IllegalArgumentException("Report interval is invalid.");
    }
}
