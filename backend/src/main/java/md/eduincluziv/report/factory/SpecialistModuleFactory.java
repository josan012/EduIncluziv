package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;

public interface SpecialistModuleFactory {
    ReportType reportType();
    DashboardRoleProfile dashboardRoleProfile();
    ReportStatisticsProvider createStatisticsProvider();
    ReportSectionProvider createSectionProvider();
    ReportIdentityPolicy createIdentityPolicy();
    default ReportModuleBundle createFamily() {
        return new ReportModuleBundle(reportType(), createStatisticsProvider(), createSectionProvider(), createIdentityPolicy());
    }
}
