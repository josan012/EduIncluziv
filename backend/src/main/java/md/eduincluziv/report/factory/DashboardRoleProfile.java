package md.eduincluziv.report.factory;

import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.user.domain.Role;

/** Dashboard role product supplied by the existing Phase 8 role-specific component family. */
public record DashboardRoleProfile(Role role, ReportType reportType, String heading) {
    public DashboardRoleProfile {
        if (role == null || reportType == null || heading == null || heading.isBlank()) {
            throw new IllegalArgumentException("Dashboard role profile values are required.");
        }
    }
}
