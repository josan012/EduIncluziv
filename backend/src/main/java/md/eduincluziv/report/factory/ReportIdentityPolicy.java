package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.security.AuthenticatedUser;

public interface ReportIdentityPolicy {
    ReportType reportType();
    String title();
    void authorize(AuthenticatedUser actor, ReportType requestedType);
}
