package md.eduincluziv.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.user.api.AccountStatus;
import md.eduincluziv.user.api.CreateUserRequest;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AccountAuthenticationServiceTest {

    @Test
    void verifiesActiveCredentialsInsideUserAndReturnsCredentialFreeSnapshot() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccount account = UserAccount.initialAdministrator("admin@example.org", "encoded-secret", "Admin", Instant.EPOCH);
        when(users.findForUpdateByEmail("admin@example.org")).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("fictional-password", "encoded-secret")).thenReturn(true);
        AccountAuthenticationService service = service(users, passwordEncoder);

        var response = service.authenticate(" Admin@Example.Org ", "fictional-password").orElseThrow();

        assertThat(response.id()).isEqualTo(account.getId());
        assertThat(response.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(java.util.Arrays.stream(response.getClass().getRecordComponents())
                .map(java.lang.reflect.RecordComponent::getName)).doesNotContain("passwordHash");
        verify(passwordEncoder).matches("fictional-password", "encoded-secret");
    }

    @Test
    void deniesInactiveAccountBeforeCredentialVerification() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserAccount account = UserAccount.pendingRegistration(
                "pending@example.org", "encoded-secret", "Pending", Instant.EPOCH);
        when(users.findForUpdateByEmail("pending@example.org")).thenReturn(Optional.of(account));
        AccountAuthenticationService service = service(users, passwordEncoder);

        assertThat(service.authenticate("pending@example.org", "fictional-password")).isEmpty();
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rechecksAdministratorAuthorityInsideTheUserOwnerBeforeCreatingAnInvitation() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        UserAccessQuery access = mock(UserAccessQuery.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UUID callerId = UUID.randomUUID();
        org.mockito.Mockito.doThrow(new md.eduincluziv.common.exception.ApiException(
                org.springframework.http.HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Denied."))
                .when(access).requireActiveRole(callerId, java.util.Set.of(Role.ADMIN));
        AccountAuthenticationService service = new AccountAuthenticationService(users, access, passwordEncoder,
                mock(AuditRecorder.class), Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.invite(callerId,
                new CreateUserRequest("new@example.org", "New Professional", Role.PSYCHOLOGIST)))
                .isInstanceOf(md.eduincluziv.common.exception.ApiException.class);

        verifyNoInteractions(users);
        verifyNoInteractions(passwordEncoder);
    }

    private static AccountAuthenticationService service(UserAccountRepository users, PasswordEncoder passwordEncoder) {
        return new AccountAuthenticationService(users, mock(UserAccessQuery.class), passwordEncoder,
                mock(AuditRecorder.class), Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
    }
}
