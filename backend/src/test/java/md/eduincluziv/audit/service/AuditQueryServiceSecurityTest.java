package md.eduincluziv.audit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.UUID;
import md.eduincluziv.audit.repository.AuditEventRepository;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;

class AuditQueryServiceSecurityTest {

    @Test
    void nonAdministratorIsRejectedBeforeQueryOrAuditRead() {
        AuditEventRepository events = mock(AuditEventRepository.class);
        AuditAuthorization access = mock(AuditAuthorization.class);
        AuditService audit = mock(AuditService.class);
        UUID actorId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(actorId, "staff@example.org", "Staff", "hash",
                Role.PSYCHOLOGIST);
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Denied."))
                .when(access).requireActiveAdministrator(actorId);
        AuditQueryService service = new AuditQueryService(events, access, audit, mock(UserAccountRepository.class));

        assertThrows(ApiException.class, () -> service.list(actor, null, null, null, null, null, 0, 25));

        verify(access).requireActiveAdministrator(actorId);
        verifyNoInteractions(events, audit);
    }

    @Test
    void administratorAuditReadIsBoundedAndItselfAudited() {
        AuditEventRepository events = mock(AuditEventRepository.class);
        AuditAuthorization access = mock(AuditAuthorization.class);
        AuditService audit = mock(AuditService.class);
        UUID actorId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(actorId, "admin@example.org", "Admin", "hash", Role.ADMIN);
        when(events.findFiltered(isNull(), isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(Page.empty());
        UserAccountRepository users = mock(UserAccountRepository.class);
        AuditQueryService service = new AuditQueryService(events, access, audit, users);

        assertEquals(0, service.list(actor, null, null, null, null, null, 0, 25).getTotalElements());

        verify(access).requireActiveAdministrator(actorId);
        verify(audit).recordSensitiveAccess(actorId, "AUDIT_EVENTS_READ", "AUDIT", null, "SUCCEEDED");
        assertThrows(ApiException.class, () -> service.list(actor, null, null, null, null, null, 0, 101));
    }
}
