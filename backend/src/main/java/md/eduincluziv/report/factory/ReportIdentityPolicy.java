package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.api.Role;

public interface ReportIdentityPolicy {
    ReportType reportType();
    String title();
    void authorize(ActorIdentity actor, Role currentRole, ReportType requestedType);
}
