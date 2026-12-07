package md.eduincluziv.report.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReportData(String title, ReportType type, ReportPeriod period, LocalDate startDate,
                         LocalDate endDate, String academicYear, UUID studentId,
                         List<ReportSection> sections, ReportStatistics statistics) {
    public ReportData {
        if (title == null || title.isBlank() || type == null || period == null || startDate == null || endDate == null
                || endDate.isBefore(startDate) || academicYear == null || statistics == null)
            throw new IllegalArgumentException("Required report data is missing or invalid.");
        sections = List.copyOf(sections);
    }
}
