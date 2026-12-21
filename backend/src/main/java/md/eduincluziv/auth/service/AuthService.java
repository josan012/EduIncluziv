package md.eduincluziv.auth.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import md.eduincluziv.auth.domain.AuthTokenPurpose;
import md.eduincluziv.auth.dto.ChangePasswordRequest;
import md.eduincluziv.auth.dto.LoginResponse;
import md.eduincluziv.auth.dto.MessageResponse;
import md.eduincluziv.auth.dto.RegistrationRequest;
import md.eduincluziv.auth.entity.AuthActionToken;
import md.eduincluziv.auth.repository.AuthActionTokenRepository;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.email.EmailGateway;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.common.security.SessionRevoker;
import md.eduincluziv.user.api.AccountAuthenticationOperations;
import md.eduincluziv.user.api.AccountStatus;
import md.eduincluziv.user.api.CreateUserRequest;
import md.eduincluziv.user.api.UserResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class AuthService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthService.class);
    private static final String MFA_CHALLENGE_USER_ID = "eduincluziv.mfa.challenge.userId";
    private static final String MFA_CHALLENGE_CREATED_AT = "eduincluziv.mfa.challenge.createdAt";
    private static final Duration EMAIL_TOKEN_LIFETIME = Duration.ofHours(24);
    private static final Duration PASSWORD_TOKEN_LIFETIME = Duration.ofMinutes(30);
    private static final Duration MFA_CHALLENGE_LIFETIME = Duration.ofMinutes(5);
    private static final String GENERIC_RECOVERY_MESSAGE =
            "If the account is eligible, instructions will be sent to its email address.";

    private final AccountAuthenticationOperations accounts;
    private final AuthActionTokenRepository tokens;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final UserDetailsService userDetailsService;
    private final TokenGenerator tokenGenerator;
    private final EmailGateway emailGateway;
    private final MfaService mfaService;
    private final SessionRevoker sessionRevoker;
    private final AuditRecorder audit;
    private final Clock clock;
    private final String publicBaseUrl;

    public AuthService(AccountAuthenticationOperations accounts,
                       AuthActionTokenRepository tokens,
                       AuthenticationManager authenticationManager,
                       SecurityContextRepository securityContextRepository,
                       UserDetailsService userDetailsService,
                       TokenGenerator tokenGenerator,
                       EmailGateway emailGateway,
                       MfaService mfaService,
                       SessionRevoker sessionRevoker,
                       AuditRecorder audit,
                       Clock clock,
                       @Value("${app.public-base-url}") String publicBaseUrl) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.userDetailsService = userDetailsService;
        this.tokenGenerator = tokenGenerator;
        this.emailGateway = emailGateway;
        this.mfaService = mfaService;
        this.sessionRevoker = sessionRevoker;
        this.audit = audit;
        this.clock = clock;
        this.publicBaseUrl = publicBaseUrl;
    }

    @Transactional
    public MessageResponse register(RegistrationRequest request) {
        ensurePasswordLength(request.password());
        accounts.register(request.email(), request.password(), request.displayName()).ifPresent(account -> {
            audit.record(null, "USER_REGISTERED", "USER", account.id(), "SUCCEEDED");
            issueEmailToken(account.id(), account.email(), AuthTokenPurpose.EMAIL_VERIFICATION,
                    EMAIL_TOKEN_LIFETIME, "Verify your EduIncluziv account", "/account/verify");
        });
        return new MessageResponse("If the address is eligible, verification instructions will be sent.");
    }

    @Transactional
    public MessageResponse createByAdministrator(UUID administratorId, CreateUserRequest request) {
        UserResponse account = accounts.invite(administratorId, request);
        audit.record(administratorId, "USER_INVITED", "USER", account.id(), "SUCCEEDED");
        issueEmailToken(account.id(), account.email(), AuthTokenPurpose.EMAIL_VERIFICATION,
                EMAIL_TOKEN_LIFETIME, "Activate your EduIncluziv account", "/account/verify");
        return new MessageResponse("Account invitation sent to the user's email address.");
    }

    @Transactional
    public MessageResponse resendVerification(String emailValue) {
        accounts.findByEmail(emailValue)
                .filter(account -> account.emailVerifiedAt() == null)
                .ifPresent(account -> issueEmailToken(account.id(), account.email(),
                        AuthTokenPurpose.EMAIL_VERIFICATION, EMAIL_TOKEN_LIFETIME,
                        "Verify your EduIncluziv account", "/account/verify"));
        return new MessageResponse(GENERIC_RECOVERY_MESSAGE);
    }

    @Transactional
    public void verifyEmail(String tokenValue) {
        AuthActionToken token = requireToken(tokenValue, AuthTokenPurpose.EMAIL_VERIFICATION);
        token.consume(clock.instant());
        accounts.verifyEmail(token.getUserId());
        audit.record(null, "EMAIL_VERIFIED", "USER", token.getUserId(), "SUCCEEDED");
    }

    @Transactional
    public MessageResponse requestPasswordRecovery(String emailValue) {
        accounts.findByEmail(emailValue)
                .filter(account -> account.status() == AccountStatus.ACTIVE)
                .ifPresent(account -> issueEmailToken(account.id(), account.email(),
                        AuthTokenPurpose.PASSWORD_RESET, PASSWORD_TOKEN_LIFETIME,
                        "Reset your EduIncluziv password", "/account/password-reset"));
        return new MessageResponse(GENERIC_RECOVERY_MESSAGE);
    }

    @Transactional
    public void completePasswordRecovery(String tokenValue, String newPassword) {
        ensurePasswordLength(newPassword);
        AuthActionToken token = requireToken(tokenValue, AuthTokenPurpose.PASSWORD_RESET);
        UserResponse account = accounts.completePasswordRecovery(token.getUserId(), newPassword);
        token.consume(clock.instant());
        tokens.deleteUnconsumed(account.id(), AuthTokenPurpose.PASSWORD_RESET);
        sessionRevoker.revokeAll(account.email());
        audit.record(null, "PASSWORD_RESET", "USER", account.id(), "SUCCEEDED");
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request, String currentSessionId) {
        ensurePasswordLength(request.currentPassword());
        ensurePasswordLength(request.newPassword());
        UserResponse account = accounts.changePassword(userId, request.currentPassword(), request.newPassword());
        tokens.deleteUnconsumed(userId, AuthTokenPurpose.PASSWORD_RESET);
        sessionRevoker.revokeOthers(account.email(), currentSessionId);
        audit.record(userId, "PASSWORD_CHANGED", "USER", userId, "SUCCEEDED");
    }

    @Transactional
    public LoginResponse login(String email, String password, String mfaCode,
                               HttpServletRequest request, HttpServletResponse response) {
        ensurePasswordLength(password);
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(normalizeEmail(email), password));
        } catch (AuthenticationException exception) {
            throw invalidCredentials();
        }
        ActorIdentity actor = requireActor(authentication);
        UserResponse account = accounts.findForUpdate(actor.id()).orElseThrow(this::invalidCredentials);
        if (account.status() != AccountStatus.ACTIVE) {
            throw invalidCredentials();
        }

        if (account.mfaEnabled()) {
            if (mfaCode == null || mfaCode.isBlank()) {
                var challengeSession = request.getSession(true);
                request.changeSessionId();
                challengeSession.setAttribute(MFA_CHALLENGE_USER_ID, account.id().toString());
                challengeSession.setAttribute(MFA_CHALLENGE_CREATED_AT, clock.instant().toEpochMilli());
                return LoginResponse.mfaChallenge();
            }
            if (!mfaService.verifyLoginCode(account.id(), mfaCode)) {
                throw invalidCredentials();
            }
        }
        authenticateSession(authentication, request, response);
        audit.record(account.id(), "LOGIN_SUCCEEDED", "AUTH_SESSION", null, "SUCCEEDED");
        return LoginResponse.authenticated(account);
    }

    @Transactional
    public LoginResponse completeMfaLogin(String code, HttpServletRequest request, HttpServletResponse response) {
        var session = request.getSession(false);
        if (session == null) {
            throw invalidCredentials();
        }
        Object userIdValue = session.getAttribute(MFA_CHALLENGE_USER_ID);
        Object createdAtValue = session.getAttribute(MFA_CHALLENGE_CREATED_AT);
        if (!(userIdValue instanceof String userIdString) || !(createdAtValue instanceof Long createdAt)
                || clock.millis() - createdAt > MFA_CHALLENGE_LIFETIME.toMillis()) {
            session.invalidate();
            throw invalidCredentials();
        }
        UUID userId;
        try {
            userId = UUID.fromString(userIdString);
        } catch (IllegalArgumentException exception) {
            session.invalidate();
            throw invalidCredentials();
        }
        UserResponse account = accounts.findForUpdate(userId).orElseThrow(this::invalidCredentials);
        if (account.status() != AccountStatus.ACTIVE || !account.mfaEnabled()
                || !mfaService.verifyLoginCode(userId, code)) {
            throw invalidCredentials();
        }
        session.removeAttribute(MFA_CHALLENGE_USER_ID);
        session.removeAttribute(MFA_CHALLENGE_CREATED_AT);
        UserDetails principal = userDetailsService.loadUserByUsername(account.email());
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        authenticateSession(authentication, request, response);
        audit.record(account.id(), "LOGIN_SUCCEEDED", "AUTH_SESSION", null, "SUCCEEDED");
        return LoginResponse.authenticated(account);
    }

    public void logout(HttpServletRequest request, HttpServletResponse response) {
        new org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler()
                .logout(request, response, SecurityContextHolder.getContext().getAuthentication());
    }

    private void authenticateSession(Authentication authentication,
                                     HttpServletRequest request,
                                     HttpServletResponse response) {
        request.getSession(true);
        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

    private void issueEmailToken(UUID userId, String email, AuthTokenPurpose purpose, Duration lifetime,
                                 String subject, String path) {
        tokens.deleteUnconsumed(userId, purpose);
        String tokenValue = tokenGenerator.generateToken();
        tokens.save(new AuthActionToken(userId, tokenGenerator.sha256(tokenValue), purpose,
                clock.instant().plus(lifetime), clock.instant()));
        String baseUrl = publicBaseUrl.replaceAll("/+$", "");
        String actionLinkLabel = UriComponentsBuilder.fromUriString(baseUrl)
                .path(path)
                .path("/")
                .build()
                .toUriString();
        String actionUrl = UriComponentsBuilder.fromUriString(baseUrl)
                .path(path)
                .path("/")
                .queryParam("token", tokenValue)
                .build()
                .toUriString();
        String textBody = "Open this one-time link to continue. It expires soon and can be used once:\n" + actionUrl;
        String htmlBody = "<p>Open this one-time link to continue. It expires soon and can be used once:</p>"
                + "<p><a href=\"" + HtmlUtils.htmlEscape(actionUrl) + "\">"
                + HtmlUtils.htmlEscape(actionLinkLabel) + "</a>"
                + HtmlUtils.htmlEscape(tokenValue) + "</p>";
        sendAfterCommit(email, subject, textBody, htmlBody);
    }

    private void sendAfterCommit(String recipient, String subject, String textBody, String htmlBody) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            sendSafely(recipient, subject, textBody, htmlBody);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                sendSafely(recipient, subject, textBody, htmlBody);
            }
        });
    }

    private void sendSafely(String recipient, String subject, String textBody, String htmlBody) {
        try {
            emailGateway.sendHtml(recipient, subject, textBody, htmlBody);
        } catch (RuntimeException exception) {
            LOGGER.error("Authentication email delivery failed; exceptionType={}", exception.getClass().getName());
        }
    }

    private AuthActionToken requireToken(String value, AuthTokenPurpose purpose) {
        if (value == null || value.isBlank()) {
            throw invalidActionToken();
        }
        return tokens.findUsable(tokenGenerator.sha256(value), purpose, clock.instant())
                .orElseThrow(this::invalidActionToken);
    }

    private ActorIdentity requireActor(Authentication authentication) {
        if (authentication.getPrincipal() instanceof ActorIdentity actor) {
            return actor;
        }
        throw invalidCredentials();
    }

    private ApiException invalidActionToken() {
        return new ApiException(HttpStatus.BAD_REQUEST, "AUTH_TOKEN_INVALID", "The supplied link is invalid or expired.");
    }

    private ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "The supplied authentication details are invalid.");
    }

    private void ensurePasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_LONG", "Password exceeds the supported length.");
        }
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
