package md.eduincluziv.user.api;

import java.util.Set;
import java.util.UUID;
import md.eduincluziv.user.domain.Role;

/**
 * User-owned account status and role checks for trusted in-process consumers.
 * Implementations resolve the current account state on every call.
 */
public interface UserAccessQuery {

    Role requireActiveRole(UUID userId, Set<Role> allowedRoles);

    void requireActiveAdministrator(UUID actorId);
}
