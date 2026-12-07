package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;

public record ReportModuleBundle(ReportType reportType, ReportStatisticsProvider statistics,
                                 ReportSectionProvider sections, ReportIdentityPolicy policy) {
    public ReportModuleBundle {
        if (reportType == null || statistics == null || sections == null || policy == null
                || statistics.reportType() != reportType || sections.reportType() != reportType
                || policy.reportType() != reportType)
            throw new IllegalArgumentException("Report module products must belong to one compatible family.");
    }
}
