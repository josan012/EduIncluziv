package md.eduincluziv.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.auth.domain.AuthTokenPurpose;
import md.eduincluziv.auth.dto.ChangePasswordRequest;
import md.eduincluziv.auth.dto.LoginResponse;
import md.eduincluziv.auth.dto.RegistrationRequest;
import md.eduincluziv.auth.entity.AuthActionToken;
import md.eduincluziv.auth.repository.AuthActionTokenRepository;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.email.EmailGateway;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.SessionRevoker;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.api.AccountAuthenticationOperations;
import md.eduincluziv.user.api.AccountStatus;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.context.SecurityContextRepository;

class AuthServiceTest {

    @Test
    void changesPasswordAfterOwnerVerificationAndRevokesOtherSessions() {
        UUID userId = UUID.randomUUID();
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        AuthActionTokenRepository tokens = mock(AuthActionTokenRepository.class);
        SessionRevoker revoker = mock(SessionRevoker.class);
        AuditRecorder audit = mock(AuditRecorder.class);
        UserResponse account = account(userId, "user@example.org");
        when(accounts.changePassword(userId, "current-password", "new-password-long")).thenReturn(account);
        AuthService service = service(accounts, tokens, mock(EmailGateway.class), revoker,
                audit, mock(AuthenticationManager.class));
        String currentSessionId = "current-session-id";

        service.changePassword(userId,
                new ChangePasswordRequest("current-password", "new-password-long"), currentSessionId);

        verify(accounts).changePassword(userId, "current-password", "new-password-long");
        verify(tokens).deleteUnconsumed(userId, AuthTokenPurpose.PASSWORD_RESET);
        verify(revoker).revokeOthers(account.email(), currentSessionId);
        verify(audit).record(userId, "PASSWORD_CHANGED", "USER", userId, "SUCCEEDED");
    }

    @Test
    void preservesIncorrectCurrentPasswordFailureWithoutRevokingSessions() {
        UUID userId = UUID.randomUUID();
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        SessionRevoker revoker = mock(SessionRevoker.class);
        when(accounts.changePassword(userId, "wrong-password", "new-password-long"))
                .thenThrow(new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CURRENT_PASSWORD",
                        "The current password is incorrect."));
        AuthService service = service(accounts, mock(AuthActionTokenRepository.class), mock(EmailGateway.class),
                revoker, mock(AuditRecorder.class), mock(AuthenticationManager.class));

        ApiException exception = assertThrows(ApiException.class,
                () -> service.changePassword(userId,
                        new ChangePasswordRequest("wrong-password", "new-password-long"), "session"));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatus());
        assertEquals("INVALID_CURRENT_PASSWORD", exception.getCode());
        verifyNoInteractions(revoker);
    }

    @Test
    void sendsOneTimeActionLinkWithoutReturningCredentialMaterial() {
        UUID userId = UUID.randomUUID();
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        AuthActionTokenRepository tokens = mock(AuthActionTokenRepository.class);
        TokenGenerator tokenGenerator = mock(TokenGenerator.class);
        EmailGateway emailGateway = mock(EmailGateway.class);
        when(accounts.register("user@example.org", "long-enough-password", "User"))
                .thenReturn(Optional.of(account(userId, "user@example.org")));
        when(tokenGenerator.generateToken()).thenReturn("abc_DEF-123");
        when(tokenGenerator.sha256("abc_DEF-123")).thenReturn("hashed-token");
        AuthService service = new AuthService(accounts, tokens, mock(AuthenticationManager.class),
                mock(SecurityContextRepository.class), mock(UserDetailsService.class), tokenGenerator,
                emailGateway, mock(MfaService.class), mock(SessionRevoker.class), mock(AuditRecorder.class),
                Clock.system(ZoneOffset.UTC), "https://frontend.example.org");

        service.register(new RegistrationRequest("user@example.org", "long-enough-password", "User"));

        verify(tokens).save(org.mockito.ArgumentMatchers.argThat(token ->
                token.getUserId().equals(userId) && token.getPurpose() == AuthTokenPurpose.EMAIL_VERIFICATION));
        ArgumentCaptor<String> textBody = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> htmlBody = ArgumentCaptor.forClass(String.class);
        verify(emailGateway).sendHtml(eq("user@example.org"), eq("Verify your EduIncluziv account"),
                textBody.capture(), htmlBody.capture());
        assertTrue(textBody.getValue().contains("/account/verify/?token=abc_DEF-123"));
        assertFalse(textBody.getValue().contains("Code:"));
        assertTrue(htmlBody.getValue().contains(
                "href=\"https://frontend.example.org/account/verify/?token=abc_DEF-123\">"
                        + "https://frontend.example.org/account/verify/</a>abc_DEF-123"));
    }

    @Test
    void rejectsPasswordsBeyondBcryptUtf8InputLimitBeforeAuthentication() {
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        AuthService service = service(mock(AccountAuthenticationOperations.class),
                mock(AuthActionTokenRepository.class), mock(EmailGateway.class), mock(SessionRevoker.class),
                mock(AuditRecorder.class), authenticationManager);
        String password = "é".repeat(37); // 37 characters but 74 UTF-8 bytes.

        ApiException exception = assertThrows(ApiException.class,
                () -> service.login("user@example.org", password, null,
                        mock(HttpServletRequest.class), mock(HttpServletResponse.class)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertEquals("PASSWORD_TOO_LONG", exception.getCode());
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void authenticatesAnActiveAccountAndPersistsTheTrustedSecurityContext() {
        UUID userId = UUID.randomUUID();
        UserResponse account = account(userId, "user@example.org");
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        SecurityContextRepository contexts = mock(SecurityContextRepository.class);
        Authentication authentication = authenticatedPrincipal(userId, account.email());
        when(authenticationManager.authenticate(any(Authentication.class))).thenReturn(authentication);
        when(accounts.findForUpdate(userId)).thenReturn(Optional.of(account));
        AuthService service = fullService(accounts, mock(AuthActionTokenRepository.class), authenticationManager,
                contexts, mock(UserDetailsService.class), mock(MfaService.class), mock(SessionRevoker.class),
                mock(AuditRecorder.class));
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        LoginResponse login = service.login(" USER@EXAMPLE.ORG ", "fictional-password", null, request, response);

        assertThat(login.mfaRequired()).isFalse();
        assertThat(login.user()).isEqualTo(account);
        verify(authenticationManager).authenticate(any(Authentication.class));
        verify(contexts).saveContext(any(SecurityContext.class), eq(request), eq(response));
        verify(accounts).findForUpdate(userId);
    }

    @Test
    void deniesInactiveAccountWithoutCreatingAnAuthenticatedSession() {
        UUID userId = UUID.randomUUID();
        UserResponse inactive = new UserResponse(userId, "user@example.org", "User", Role.PSYCHOLOGIST,
                AccountStatus.PENDING_VERIFICATION, null, false, Instant.EPOCH);
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        SecurityContextRepository contexts = mock(SecurityContextRepository.class);
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authenticatedPrincipal(userId, inactive.email()));
        when(accounts.findForUpdate(userId)).thenReturn(Optional.of(inactive));
        AuthService service = fullService(accounts, mock(AuthActionTokenRepository.class), authenticationManager,
                contexts, mock(UserDetailsService.class), mock(MfaService.class), mock(SessionRevoker.class),
                mock(AuditRecorder.class));

        ApiException exception = assertThrows(ApiException.class, () -> service.login(inactive.email(),
                "fictional-password", null, new MockHttpServletRequest(), new MockHttpServletResponse()));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatus());
        assertEquals("INVALID_CREDENTIALS", exception.getCode());
        verifyNoInteractions(contexts);
    }

    @Test
    void createsOnlyAnMfaChallengeSessionUntilTheSecondFactorIsVerified() {
        UUID userId = UUID.randomUUID();
        UserResponse account = new UserResponse(userId, "user@example.org", "User", Role.PSYCHOLOGIST,
                AccountStatus.ACTIVE, Instant.EPOCH, true, Instant.EPOCH);
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        SecurityContextRepository contexts = mock(SecurityContextRepository.class);
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authenticatedPrincipal(userId, account.email()));
        when(accounts.findForUpdate(userId)).thenReturn(Optional.of(account));
        AuthService service = fullService(accounts, mock(AuthActionTokenRepository.class), authenticationManager,
                contexts, mock(UserDetailsService.class), mock(MfaService.class), mock(SessionRevoker.class),
                mock(AuditRecorder.class));
        MockHttpServletRequest request = new MockHttpServletRequest();

        LoginResponse login = service.login(account.email(), "fictional-password", null,
                request, new MockHttpServletResponse());

        assertThat(login.mfaRequired()).isTrue();
        assertThat(login.user()).isNull();
        assertThat(request.getSession(false).getAttribute("eduincluziv.mfa.challenge.userId"))
                .isEqualTo(userId.toString());
        verifyNoInteractions(contexts);
    }

    @Test
    void completesMfaChallengeOnlyAfterCurrentActiveAccountAndSecondFactorChecks() {
        UUID userId = UUID.randomUUID();
        UserResponse account = new UserResponse(userId, "user@example.org", "User", Role.PSYCHOLOGIST,
                AccountStatus.ACTIVE, Instant.EPOCH, true, Instant.EPOCH);
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        MfaService mfa = mock(MfaService.class);
        UserDetailsService userDetails = mock(UserDetailsService.class);
        SecurityContextRepository contexts = mock(SecurityContextRepository.class);
        SessionRevoker revoker = mock(SessionRevoker.class);
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        AuthenticatedUser principal = new AuthenticatedUser(userId, account.email(), "User", "", Role.PSYCHOLOGIST);
        when(accounts.findForUpdate(userId)).thenReturn(Optional.of(account));
        when(mfa.verifyLoginCode(userId, "654321")).thenReturn(true);
        when(userDetails.loadUserByUsername(account.email())).thenReturn(principal);
        AuthService service = fullService(accounts, mock(AuthActionTokenRepository.class), authenticationManager,
                contexts, userDetails, mfa, revoker, mock(AuditRecorder.class));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession(true).setAttribute("eduincluziv.mfa.challenge.userId", userId.toString());
        request.getSession(false).setAttribute("eduincluziv.mfa.challenge.createdAt", Instant.parse("2026-02-01T00:00:00Z").toEpochMilli());

        LoginResponse login = service.completeMfaLogin("654321", request, new MockHttpServletResponse());

        assertThat(login.mfaRequired()).isFalse();
        assertThat(login.user()).isEqualTo(account);
        verify(mfa).verifyLoginCode(userId, "654321");
        verify(contexts).saveContext(any(SecurityContext.class), eq(request), any());
        verify(authenticationManager, org.mockito.Mockito.never()).authenticate(any(Authentication.class));
        verifyNoInteractions(revoker);
    }

    @Test
    void rejectsMissingOrExpiredPasswordRecoveryTokensWithoutChangingTheAccount() {
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        AuthActionTokenRepository tokens = mock(AuthActionTokenRepository.class);
        TokenGenerator tokenGenerator = mock(TokenGenerator.class);
        when(tokenGenerator.sha256("expired-token")).thenReturn("hash");
        when(tokens.findUsable(eq("hash"), eq(AuthTokenPurpose.PASSWORD_RESET), any(Instant.class)))
                .thenReturn(Optional.empty());
        AuthService service = new AuthService(accounts, tokens, mock(AuthenticationManager.class),
                mock(SecurityContextRepository.class), mock(UserDetailsService.class), tokenGenerator,
                mock(EmailGateway.class), mock(MfaService.class), mock(SessionRevoker.class),
                mock(AuditRecorder.class), Clock.fixed(Instant.EPOCH, ZoneOffset.UTC),
                "https://frontend.example.org");

        ApiException exception = assertThrows(ApiException.class,
                () -> service.completePasswordRecovery("expired-token", "new-fictional-password"));

        assertEquals("AUTH_TOKEN_INVALID", exception.getCode());
        verifyNoInteractions(accounts);
    }

    @Test
    void completesPasswordRecoveryAndRevokesEveryExistingSession() {
        UUID userId = UUID.randomUUID();
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        AuthActionTokenRepository tokens = mock(AuthActionTokenRepository.class);
        TokenGenerator tokenGenerator = mock(TokenGenerator.class);
        SessionRevoker revoker = mock(SessionRevoker.class);
        AuditRecorder audit = mock(AuditRecorder.class);
        UserResponse account = account(userId, "user@example.org");
        AuthActionToken token = new AuthActionToken(userId, "hash", AuthTokenPurpose.PASSWORD_RESET,
                Instant.parse("2026-02-02T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"));
        when(tokenGenerator.sha256("one-time-token")).thenReturn("hash");
        when(tokens.findUsable("hash", AuthTokenPurpose.PASSWORD_RESET,
                Instant.parse("2026-02-01T00:00:00Z"))).thenReturn(Optional.of(token));
        when(accounts.completePasswordRecovery(userId, "new-fictional-password-long")).thenReturn(account);
        AuthService service = new AuthService(accounts, tokens, mock(AuthenticationManager.class),
                mock(SecurityContextRepository.class), mock(UserDetailsService.class), tokenGenerator,
                mock(EmailGateway.class), mock(MfaService.class), revoker, audit,
                Clock.fixed(Instant.parse("2026-02-01T00:00:00Z"), ZoneOffset.UTC),
                "https://frontend.example.org");

        service.completePasswordRecovery("one-time-token", "new-fictional-password-long");

        assertThat(token.getConsumedAt()).isEqualTo(Instant.parse("2026-02-01T00:00:00Z"));
        verify(accounts).completePasswordRecovery(userId, "new-fictional-password-long");
        verify(tokens).deleteUnconsumed(userId, AuthTokenPurpose.PASSWORD_RESET);
        verify(revoker).revokeAll(account.email());
        verify(audit).record(null, "PASSWORD_RESET", "USER", userId, "SUCCEEDED");
    }

    private static AuthService service(AccountAuthenticationOperations accounts,
                                       AuthActionTokenRepository tokens,
                                       EmailGateway emailGateway,
                                       SessionRevoker sessionRevoker,
                                       AuditRecorder audit,
                                       AuthenticationManager authenticationManager) {
        return new AuthService(accounts, tokens, authenticationManager, mock(SecurityContextRepository.class),
                mock(UserDetailsService.class), mock(TokenGenerator.class), emailGateway, mock(MfaService.class),
                sessionRevoker, audit, Clock.fixed(Instant.parse("2026-02-01T00:00:00Z"), ZoneOffset.UTC),
                "https://frontend.example.org");
    }

    private static UserResponse account(UUID id, String email) {
        return new UserResponse(id, email, "User", Role.PSYCHOLOGIST, AccountStatus.ACTIVE,
                Instant.parse("2026-01-01T00:00:00Z"), false, Instant.parse("2026-01-01T00:00:00Z"));
    }

    private static Authentication authenticatedPrincipal(UUID id, String email) {
        AuthenticatedUser principal = new AuthenticatedUser(id, email, "User", "", Role.PSYCHOLOGIST);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    private static AuthService fullService(AccountAuthenticationOperations accounts,
                                           AuthActionTokenRepository tokens,
                                           AuthenticationManager authenticationManager,
                                           SecurityContextRepository contexts,
                                           UserDetailsService userDetailsService,
                                           MfaService mfaService,
                                           SessionRevoker sessionRevoker,
                                           AuditRecorder audit) {
        return new AuthService(accounts, tokens, authenticationManager, contexts, userDetailsService,
                mock(TokenGenerator.class), mock(EmailGateway.class), mfaService, sessionRevoker, audit,
                Clock.fixed(Instant.parse("2026-02-01T00:00:00Z"), ZoneOffset.UTC),
                "https://frontend.example.org");
    }
}
