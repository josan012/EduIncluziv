package md.eduincluziv.report.factory;

import java.util.List;
import md.eduincluziv.report.domain.ReportDataContext;
import md.eduincluziv.report.domain.ReportSection;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.domain.ReportStatistics;

public interface ReportSectionProvider {
    ReportType reportType();
    List<ReportSection> sections(ReportDataContext context, ReportStatistics statistics);
}
