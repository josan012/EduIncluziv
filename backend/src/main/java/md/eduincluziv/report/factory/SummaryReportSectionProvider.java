package md.eduincluziv.report.factory;

import java.util.List;
import md.eduincluziv.report.domain.ReportDataContext;
import md.eduincluziv.report.domain.ReportSection;
import md.eduincluziv.report.domain.ReportStatistics;
import md.eduincluziv.report.domain.ReportType;

public final class SummaryReportSectionProvider implements ReportSectionProvider {
    private final ReportType type;
    public SummaryReportSectionProvider(ReportType type) { this.type = type; }
    @Override public ReportType reportType() { return type; }
    @Override public List<ReportSection> sections(ReportDataContext context, ReportStatistics statistics) {
        return List.of(ReportSection.table("Activity totals", List.of("Metric", "Total"), List.of(
                List.of("Assessments recorded in period", Long.toString(statistics.assessmentCount())),
                List.of("Professional sessions involving the student", Long.toString(statistics.professionalSessionCount())))));
    }
}
