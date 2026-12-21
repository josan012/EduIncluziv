package md.eduincluziv.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.event.AfterCommitEventPublisher;
import java.util.Set;
import md.eduincluziv.security.SessionRevocationService;
import md.eduincluziv.user.domain.AccountStatus;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class UserAdministrationServiceTest {

    private final UserAccountRepository users = org.mockito.Mockito.mock(UserAccountRepository.class);
    private final SessionRevocationService sessions = org.mockito.Mockito.mock(SessionRevocationService.class);
    private final AuditRecorder audit = org.mockito.Mockito.mock(AuditRecorder.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final UserAccessQuery access = org.mockito.Mockito.mock(UserAccessQuery.class);
    private final UserAdministrationService service = new UserAdministrationService(users, sessions, audit, clock,
            org.mockito.Mockito.mock(AfterCommitEventPublisher.class), access);

    @Test
    void roleChangeInvalidatesExistingSessionsAndAuditsTheOperation() {
        UserAccount actor = UserAccount.initialAdministrator("admin@example.org", "hash", "Admin", clock.instant());
        UUID actorId = actor.getId();
        UserAccount target = UserAccount.pendingRegistration("professional@example.org", "hash", "Professional", clock.instant());
        when(users.findForRoleStatusUpdate(Role.ADMIN, AccountStatus.ACTIVE)).thenReturn(List.of(
                actor,
                UserAccount.initialAdministrator("admin2@example.org", "hash", "Admin Two", clock.instant())));
        when(users.findForUpdateById(target.getId())).thenReturn(Optional.of(target));

        var result = service.changeRole(actorId, target.getId(), Role.PSYCHOLOGIST);

        assertEquals(Role.PSYCHOLOGIST, result.role());
        verify(sessions).revokeAll("professional@example.org");
        verify(audit).record(actorId, "USER_ROLE_CHANGED", "USER", target.getId(), "SUCCEEDED");
        verify(access).requireActiveRole(actorId, Set.of(Role.ADMIN));
    }

    @Test
    void preventsDemotionOfTheLastActiveAdministrator() {
        UserAccount administrator = UserAccount.initialAdministrator("admin@example.org", "hash", "Admin", clock.instant());
        when(users.findForRoleStatusUpdate(Role.ADMIN, AccountStatus.ACTIVE)).thenReturn(List.of(administrator));
        when(users.findForUpdateById(administrator.getId())).thenReturn(Optional.of(administrator));

        ApiException exception = assertThrows(ApiException.class,
                () -> service.changeRole(administrator.getId(), administrator.getId(), Role.NO_ROLE));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(sessions, never()).revokeAll(administrator.getEmail());
    }

    @Test
    void directServiceInvocationStillRequiresActiveAdministrator() {
        UUID actorId = UUID.randomUUID();
        org.mockito.Mockito.doThrow(new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Denied."))
                .when(access).requireActiveRole(actorId, Set.of(Role.ADMIN));

        assertThrows(ApiException.class, () -> service.suspend(actorId, UUID.randomUUID()));

        verify(users, never()).findForRoleStatusUpdate(Role.ADMIN, AccountStatus.ACTIVE);
        verify(users, never()).findForUpdateById(org.mockito.ArgumentMatchers.any());
    }
}
