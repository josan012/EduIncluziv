package md.eduincluziv.dashboard.dto;

import java.time.Instant;
import java.util.Map;
import md.eduincluziv.user.domain.Role;

public record AdministratorDashboardResponse(Role role, String heading, Instant generatedAt,
                                              long registeredAccounts, long awaitingRoleAssignment,
                                              long suspendedAccounts, Map<Role, Long> accountsByRole)
        implements DashboardResponse {
    public AdministratorDashboardResponse {
        accountsByRole = Map.copyOf(accountsByRole);
    }
}
