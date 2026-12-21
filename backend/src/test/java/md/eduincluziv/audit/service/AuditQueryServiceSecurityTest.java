package md.eduincluziv.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.audit.entity.AuditEvent;
import md.eduincluziv.audit.repository.AuditEventRepository;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.user.api.UserDirectoryQuery;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

class AuditQueryServiceSecurityTest {

    @Test
    void nonAdministratorIsRejectedBeforeQueryOrAuditRead() {
        AuditEventRepository events = mock(AuditEventRepository.class);
        UserAccessQuery access = mock(UserAccessQuery.class);
        AuditService audit = mock(AuditService.class);
        UserDirectoryQuery users = mock(UserDirectoryQuery.class);
        UUID actorId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(actorId, "staff@example.org", "Staff", "hash",
                Role.PSYCHOLOGIST);
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Denied."))
                .when(access).requireActiveAdministrator(actorId);
        AuditQueryService service = new AuditQueryService(events, access, audit, users);

        assertThrows(ApiException.class, () -> service.list(actor, null, null, null, null, null, 0, 25));

        verify(access).requireActiveAdministrator(actorId);
        verifyNoInteractions(events, audit, users);
    }

    @Test
    void administratorAuditReadIsBoundedAndItselfAudited() {
        AuditEventRepository events = mock(AuditEventRepository.class);
        UserAccessQuery access = mock(UserAccessQuery.class);
        AuditService audit = mock(AuditService.class);
        UserDirectoryQuery users = mock(UserDirectoryQuery.class);
        UUID administratorId = UUID.randomUUID();
        UUID missingActorId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(administratorId, "admin@example.org", "Admin", "hash",
                Role.ADMIN);
        Instant occurredAt = Instant.parse("2026-12-01T12:00:00Z");
        Page<AuditEvent> auditPage = new PageImpl<>(List.of(
                new AuditEvent(administratorId, "USER_SUSPENDED", "USER", missingActorId.toString(),
                        "SUCCEEDED", occurredAt),
                new AuditEvent(null, "BOOTSTRAP", "USER", null, "SUCCEEDED", occurredAt),
                new AuditEvent(missingActorId, "USER_CREATED", "USER", missingActorId.toString(),
                        "SUCCEEDED", occurredAt)), PageRequest.of(0, 25), 3);
        when(events.findFiltered(isNull(), isNull(), isNull(), isNull(), isNull(), any())).thenReturn(auditPage);
        when(users.displayNamesByIds(administratorId, Set.of(administratorId, missingActorId)))
                .thenReturn(Map.of(administratorId, "Admin"));
        AuditQueryService service = new AuditQueryService(events, access, audit, users);

        Page<?> result = service.list(actor, null, null, null, null, null, 0, 25);

        assertThat(result.getContent()).extracting("actorDisplayName").containsExactly("Admin", null, null);
        verify(access).requireActiveAdministrator(administratorId);
        verify(users).displayNamesByIds(administratorId, Set.of(administratorId, missingActorId));
        verify(audit).recordSensitiveAccess(administratorId, "AUDIT_EVENTS_READ", "AUDIT", null, "SUCCEEDED");
        assertThrows(ApiException.class, () -> service.list(actor, null, null, null, null, null, 0, 101));
    }
}
