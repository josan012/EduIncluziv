package md.eduincluziv.user.service;

import java.util.Set;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditAuthorization;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.user.domain.AccountStatus;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAccessService implements AuditAuthorization, UserAccessQuery {

    private final UserAccountRepository users;

    public UserAccessService(UserAccountRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    @Override
    public Role requireActiveRole(UUID userId, Set<Role> allowedRoles) {
        UserAccount account = users.findById(userId).orElseThrow(this::accessDenied);
        if (account.getStatus() != AccountStatus.ACTIVE || !allowedRoles.contains(account.getRole())) {
            throw accessDenied();
        }
        return account.getRole();
    }

    @Override
    public void requireActiveAdministrator(UUID actorId) {
        requireActiveRole(actorId, Set.of(Role.ADMIN));
    }

    private ApiException accessDenied() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not authorized to access this resource.");
    }
}
