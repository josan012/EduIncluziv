package md.eduincluziv.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.auth.repository.AuthActionTokenRepository;
import md.eduincluziv.auth.dto.ChangePasswordRequest;
import md.eduincluziv.auth.dto.RegistrationRequest;
import md.eduincluziv.common.security.SessionRevoker;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.notification.EmailGateway;
import md.eduincluziv.security.SessionRevocationService;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.user.entity.UserAccount;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;

class AuthServiceTest {

    @Test
    void changesPasswordAfterVerifyingCurrentAndRevokesOtherSessions() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        AuthActionTokenRepository tokens = mock(AuthActionTokenRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        SessionRevoker revoker = mock(SessionRevoker.class);
        AuditRecorder audit = mock(AuditRecorder.class);
        UserAccount user = UserAccount.initialAdministrator("user@example.org", "old-hash", "User",
                Instant.parse("2026-01-01T00:00:00Z"));
        when(users.findForUpdateById(user.getId())).thenReturn(Optional.of(user));
        when(encoder.matches("current-password", "old-hash")).thenReturn(true);
        when(encoder.encode("new-password-long")).thenReturn("new-hash");
        AuthService service = new AuthService(users, tokens, mock(AuthenticationManager.class),
                mock(SecurityContextRepository.class), mock(UserDetailsService.class), encoder,
                mock(TokenGenerator.class), mock(EmailGateway.class), mock(MfaService.class), revoker,
                audit, Clock.fixed(Instant.parse("2026-02-01T00:00:00Z"), ZoneOffset.UTC),
                "https://frontend.example.org");
        String currentSessionId = "current-session-id";

        service.changePassword(user.getId(),
                new ChangePasswordRequest("current-password", "new-password-long"), currentSessionId);

        assertEquals("new-hash", user.getPasswordHash());
        verify(tokens).deleteUnconsumed(user.getId(), md.eduincluziv.auth.domain.AuthTokenPurpose.PASSWORD_RESET);
        verify(revoker).revokeOthers(user.getEmail(), currentSessionId);
        verify(audit).record(user.getId(), "PASSWORD_CHANGED", "USER", user.getId(), "SUCCEEDED");
    }

    @Test
    void rejectsIncorrectCurrentPasswordWithoutChangingCredentials() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        SessionRevoker revoker = mock(SessionRevoker.class);
        UserAccount user = UserAccount.initialAdministrator("user@example.org", "old-hash", "User",
                Instant.parse("2026-01-01T00:00:00Z"));
        when(users.findForUpdateById(user.getId())).thenReturn(Optional.of(user));
        when(encoder.matches("wrong-password", "old-hash")).thenReturn(false);
        AuthService service = new AuthService(users, mock(AuthActionTokenRepository.class),
                mock(AuthenticationManager.class), mock(SecurityContextRepository.class),
                mock(UserDetailsService.class), encoder, mock(TokenGenerator.class),
                mock(EmailGateway.class), mock(MfaService.class), revoker, mock(AuditRecorder.class),
                Clock.systemUTC(), "https://frontend.example.org");

        ApiException exception = assertThrows(ApiException.class,
                () -> service.changePassword(user.getId(),
                        new ChangePasswordRequest("wrong-password", "new-password-long"), "session"));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatus());
        assertEquals("INVALID_CURRENT_PASSWORD", exception.getCode());
        assertEquals("old-hash", user.getPasswordHash());
        verifyNoInteractions(revoker);
    }

    @Test
    void sendsOneTimeActionLinkWithTokenQueryParameter() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        AuthActionTokenRepository tokens = mock(AuthActionTokenRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        TokenGenerator tokenGenerator = mock(TokenGenerator.class);
        EmailGateway emailGateway = mock(EmailGateway.class);
        when(users.existsByEmail("user@example.org")).thenReturn(false);
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode("long-enough-password")).thenReturn("bcrypt-hash");
        when(tokenGenerator.generateToken()).thenReturn("abc_DEF-123");
        when(tokenGenerator.sha256("abc_DEF-123")).thenReturn("hashed-token");
        AuthService service = new AuthService(users, tokens, mock(AuthenticationManager.class),
                mock(SecurityContextRepository.class), mock(UserDetailsService.class), passwordEncoder,
                tokenGenerator, emailGateway, mock(MfaService.class), mock(SessionRevocationService.class),
                mock(AuditRecorder.class), Clock.system(ZoneOffset.UTC), "https://frontend.example.org");

        service.register(new RegistrationRequest("user@example.org", "long-enough-password", "User"));

        ArgumentCaptor<String> textBody = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> htmlBody = ArgumentCaptor.forClass(String.class);
        verify(emailGateway).sendHtml(eq("user@example.org"), eq("Verify your EduIncluziv account"),
                textBody.capture(), htmlBody.capture());
        org.junit.jupiter.api.Assertions.assertTrue(
                textBody.getValue().contains("/account/verify/?token=abc_DEF-123"));
        org.junit.jupiter.api.Assertions.assertFalse(textBody.getValue().contains("Code:"));
        org.junit.jupiter.api.Assertions.assertTrue(htmlBody.getValue().contains(
                "href=\"https://frontend.example.org/account/verify/?token=abc_DEF-123\">"
                        + "https://frontend.example.org/account/verify/</a>abc_DEF-123"));
    }

    @Test
    void rejectsPasswordsBeyondBcryptUtf8InputLimitBeforeAuthentication() {
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        AuthService service = new AuthService(
                mock(UserAccountRepository.class), mock(AuthActionTokenRepository.class), authenticationManager,
                mock(SecurityContextRepository.class), mock(UserDetailsService.class), mock(PasswordEncoder.class),
                mock(TokenGenerator.class), mock(EmailGateway.class), mock(MfaService.class),
                mock(SessionRevocationService.class), mock(AuditRecorder.class), Clock.system(ZoneOffset.UTC),
                "https://frontend.example.org");
        String password = "é".repeat(37); // 37 characters but 74 UTF-8 bytes.

        ApiException exception = assertThrows(ApiException.class,
                () -> service.login("user@example.org", password, null,
                        mock(HttpServletRequest.class), mock(HttpServletResponse.class)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertEquals("PASSWORD_TOO_LONG", exception.getCode());
        verifyNoInteractions(authenticationManager);
    }
}
