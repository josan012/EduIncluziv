package md.eduincluziv.user.service;

import java.time.Clock;
import java.util.UUID;
import md.eduincluziv.common.event.AfterCommitEventPublisher;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.SessionRevoker;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.user.domain.AccountStatus;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.dto.UserResponse;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.user.event.UserReactivatedEvent;
import md.eduincluziv.user.event.UserRoleChangedEvent;
import md.eduincluziv.user.event.UserSuspendedEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAdministrationService {

    private final UserAccountRepository users;
    private final SessionRevoker sessionRevocationService;
    private final AuditRecorder auditService;
    private final Clock clock;
    private final AfterCommitEventPublisher events;
    private final UserAccessQuery access;

    public UserAdministrationService(UserAccountRepository users,
                                     SessionRevoker sessionRevocationService,
                                     AuditRecorder auditService,
                                     Clock clock,
                                     AfterCommitEventPublisher events,
                                     UserAccessQuery access) {
        this.users = users;
        this.sessionRevocationService = sessionRevocationService;
        this.auditService = auditService;
        this.clock = clock;
        this.events = events;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> findUsers(String query, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        }
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<UserAccount> result = query == null || query.isBlank()
                ? users.findAll(pageRequest)
                : users.findByEmailContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(
                        query.trim(), query.trim(), pageRequest);
        return result.map(UserAdministrationService::toResponse);
    }

    @Transactional(readOnly = true)
    public UserResponse findUser(UUID userId) {
        return toResponse(getUser(userId));
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        return toResponse(getUser(userId));
    }

    @Transactional
    public UserResponse updateDisplayName(UUID actorId, String displayName) {
        UserAccount actor = getUser(actorId);
        actor.updateDisplayName(displayName, clock.instant());
        return toResponse(actor);
    }

    @Transactional
    public UserResponse changeRole(UUID actorId, UUID targetId, Role role) {
        requireAdministrator(actorId);
        var activeAdministrators = users.findForRoleStatusUpdate(Role.ADMIN, AccountStatus.ACTIVE);
        requireLockedAdministrator(actorId, activeAdministrators);
        UserAccount target = getUserForUpdate(targetId);
        if (target.getRole() == Role.ADMIN && role != Role.ADMIN
                && activeAdministrators.size() <= 1) {
            throw new ApiException(HttpStatus.CONFLICT, "LAST_ADMIN_ROLE", "The last active administrator cannot be demoted.");
        }
        var changedAt = clock.instant();
        target.changeRole(role, changedAt);
        sessionRevocationService.revokeAll(target.getEmail());
        auditService.record(actorId, "USER_ROLE_CHANGED", "USER", targetId, "SUCCEEDED");
        events.publish(new UserRoleChangedEvent(UUID.randomUUID(), actorId, targetId, role, changedAt));
        return toResponse(target);
    }

    @Transactional
    public UserResponse suspend(UUID actorId, UUID targetId) {
        requireAdministrator(actorId);
        var activeAdministrators = users.findForRoleStatusUpdate(Role.ADMIN, AccountStatus.ACTIVE);
        requireLockedAdministrator(actorId, activeAdministrators);
        UserAccount target = getUserForUpdate(targetId);
        if (actorId.equals(targetId)) {
            throw new ApiException(HttpStatus.CONFLICT, "SELF_SUSPENSION_NOT_ALLOWED", "Administrators cannot suspend their own account.");
        }
        if (target.getStatus() == AccountStatus.ACTIVE && target.getRole() == Role.ADMIN
                && activeAdministrators.size() <= 1) {
            throw new ApiException(HttpStatus.CONFLICT, "LAST_ADMIN_SUSPENSION", "The last active administrator cannot be suspended.");
        }
        var suspendedAt = clock.instant();
        target.suspend(suspendedAt);
        sessionRevocationService.revokeAll(target.getEmail());
        auditService.record(actorId, "USER_SUSPENDED", "USER", targetId, "SUCCEEDED");
        events.publish(new UserSuspendedEvent(UUID.randomUUID(), actorId, targetId, suspendedAt));
        return toResponse(target);
    }

    @Transactional
    public UserResponse reactivate(UUID actorId, UUID targetId) {
        requireAdministrator(actorId);
        var activeAdministrators = users.findForRoleStatusUpdate(Role.ADMIN, AccountStatus.ACTIVE);
        requireLockedAdministrator(actorId, activeAdministrators);
        UserAccount target = getUserForUpdate(targetId);
        if (target.getStatus() != AccountStatus.SUSPENDED) {
            throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_NOT_SUSPENDED", "Only suspended accounts can be reactivated.");
        }
        var reactivatedAt = clock.instant();
        target.reactivate(reactivatedAt);
        auditService.record(actorId, "USER_REACTIVATED", "USER", targetId, "SUCCEEDED");
        events.publish(new UserReactivatedEvent(UUID.randomUUID(), actorId, targetId, reactivatedAt));
        return toResponse(target);
    }

    private UserAccount getUser(UUID id) {
        return users.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "The requested user was not found."));
    }

    private void requireAdministrator(UUID actorId) {
        if (actorId == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not authorized to access this resource.");
        }
        access.requireActiveRole(actorId, java.util.Set.of(Role.ADMIN));
    }

    private void requireLockedAdministrator(UUID actorId, java.util.List<UserAccount> lockedAdministrators) {
        if (lockedAdministrators.stream().noneMatch(user -> user.getId().equals(actorId))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not authorized to access this resource.");
        }
    }

    private UserAccount getUserForUpdate(UUID id) {
        return users.findForUpdateById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "The requested user was not found."));
    }

    public static UserResponse toResponse(UserAccount account) {
        return new UserResponse(account.getId(), account.getEmail(), account.getDisplayName(), account.getRole(),
                account.getStatus(), account.getEmailVerifiedAt(), account.isMfaEnabled(), account.getCreatedAt());
    }
}
