package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.assessment.api.AssessmentReportStatisticsQuery;
import md.eduincluziv.session.api.SessionReportStatisticsQuery;
import md.eduincluziv.user.api.Role;

abstract class AbstractSpecialistModuleFactory implements SpecialistModuleFactory {
    private final ReportType reportType;
    private final Role requiredRole;
    private final String title;
    private final AssessmentReportStatisticsQuery assessments;
    private final SessionReportStatisticsQuery sessions;
    AbstractSpecialistModuleFactory(ReportType reportType, Role requiredRole, String title,
                                    AssessmentReportStatisticsQuery assessments, SessionReportStatisticsQuery sessions) {
        this.reportType = reportType; this.requiredRole = requiredRole; this.title = title;
        this.assessments = assessments; this.sessions = sessions;
    }
    @Override public ReportType reportType() { return reportType; }
    @Override public DashboardRoleProfile dashboardRoleProfile() {
        return new DashboardRoleProfile(requiredRole, reportType, title);
    }
    @Override public ReportStatisticsProvider createStatisticsProvider() {
        return new RepositoryReportStatisticsProvider(reportType, assessments, sessions);
    }
    @Override public ReportSectionProvider createSectionProvider() { return new SummaryReportSectionProvider(reportType); }
    @Override public ReportIdentityPolicy createIdentityPolicy() {
        return new ReportIdentityPolicy() {
            @Override public ReportType reportType() { return reportType; }
            @Override public String title() { return title; }
            @Override public void authorize(ActorIdentity actor, Role currentRole, ReportType requestedType) {
                if (reportType == ReportType.INSTITUTIONAL)
                    throw new md.eduincluziv.common.exception.ApiException(org.springframework.http.HttpStatus.FORBIDDEN,
                            "INSTITUTIONAL_REPORT_POLICY_UNCONFIGURED",
                            "Institutional reporting is unavailable until an aggregation policy is approved.");
                if (requestedType != reportType || actor == null || currentRole != requiredRole)
                    throw new md.eduincluziv.common.exception.ApiException(org.springframework.http.HttpStatus.FORBIDDEN,
                            "REPORT_TYPE_FORBIDDEN", "The requested report type is not available to this account.");
            }
        };
    }
}
