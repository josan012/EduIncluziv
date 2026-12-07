package md.eduincluziv.auth.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import java.util.Objects;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.auth.domain.AuthTokenPurpose;
import md.eduincluziv.auth.dto.LoginResponse;
import md.eduincluziv.auth.dto.MessageResponse;
import md.eduincluziv.auth.dto.RegistrationRequest;
import md.eduincluziv.auth.dto.ChangePasswordRequest;
import md.eduincluziv.auth.entity.AuthActionToken;
import md.eduincluziv.auth.repository.AuthActionTokenRepository;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.notification.EmailGateway;
import md.eduincluziv.user.dto.UserResponse;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.user.service.UserAdministrationService;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.common.security.SessionRevoker;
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
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.HtmlUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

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

    private final UserAccountRepository users;
    private final AuthActionTokenRepository tokens;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final UserDetailsService userDetailsService;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    private final TokenGenerator tokenGenerator;
    private final EmailGateway emailGateway;
    private final MfaService mfaService;
    private final SessionRevoker sessionRevocationService;
    private final AuditService auditService;
    private final Clock clock;
    private final String publicBaseUrl;

    public AuthService(UserAccountRepository users,
                       AuthActionTokenRepository tokens,
                       AuthenticationManager authenticationManager,
                       SecurityContextRepository securityContextRepository,
                       UserDetailsService userDetailsService,
                       org.springframework.security.crypto.password.PasswordEncoder passwordEncoder,
                       TokenGenerator tokenGenerator,
                       EmailGateway emailGateway,
                       MfaService mfaService,
                       SessionRevoker sessionRevocationService,
                       AuditService auditService,
                       Clock clock,
                       @Value("${app.public-base-url}") String publicBaseUrl) {
        this.users = users;
        this.tokens = tokens;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.userDetailsService = userDetailsService;
        this.passwordEncoder = passwordEncoder;
        this.tokenGenerator = tokenGenerator;
        this.emailGateway = emailGateway;
        this.mfaService = mfaService;
        this.sessionRevocationService = sessionRevocationService;
        this.auditService = auditService;
        this.clock = clock;
        this.publicBaseUrl = publicBaseUrl;
    }

    @Transactional
    public MessageResponse register(RegistrationRequest request) {
        ensurePasswordLength(request.password());
        String email = UserAccount.normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            return new MessageResponse("If the address is eligible, verification instructions will be sent.");
        }
        UserAccount user = users.save(UserAccount.pendingRegistration(email,
                passwordEncoder.encode(request.password()), request.displayName(), clock.instant()));
        auditService.record(null, "USER_REGISTERED", "USER", user.getId(), "SUCCEEDED");
        issueEmailToken(user, AuthTokenPurpose.EMAIL_VERIFICATION, EMAIL_TOKEN_LIFETIME,
                "Verify your EduIncluziv account", "/account/verify");
        return new MessageResponse("If the address is eligible, verification instructions will be sent.");
    }

    @Transactional
    public MessageResponse createByAdministrator(UUID administratorId,
                                                  md.eduincluziv.user.dto.CreateUserRequest request) {
        // Reuse the public validation and generic response while ensuring only an active
        // administrator can provision an account. The user chooses their password after verification.
        users.findById(administratorId)
                .filter(user -> user.getStatus() == md.eduincluziv.user.domain.AccountStatus.ACTIVE
                        && user.getRole() == md.eduincluziv.user.domain.Role.ADMIN)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED",
                        "You are not authorized to access this resource."));
        String email = UserAccount.normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED",
                    "An account with this email address already exists.");
        }
        UserAccount user = UserAccount.pendingRegistration(email,
                passwordEncoder.encode(tokenGenerator.generateToken()), request.displayName(), clock.instant());
        user.changeRole(request.role(), clock.instant());
        users.save(user);
        auditService.record(administratorId, "USER_INVITED", "USER", user.getId(), "SUCCEEDED");
        issueEmailToken(user, AuthTokenPurpose.EMAIL_VERIFICATION, EMAIL_TOKEN_LIFETIME,
                "Activate your EduIncluziv account", "/account/verify");
        return new MessageResponse("Account invitation sent to the user's email address.");
    }

    @Transactional
    public MessageResponse resendVerification(String emailValue) {
        users.findByEmail(UserAccount.normalizeEmail(emailValue))
                .filter(user -> user.getEmailVerifiedAt() == null)
                .ifPresent(user -> issueEmailToken(user, AuthTokenPurpose.EMAIL_VERIFICATION,
                        EMAIL_TOKEN_LIFETIME, "Verify your EduIncluziv account", "/account/verify"));
        return new MessageResponse(GENERIC_RECOVERY_MESSAGE);
    }

    @Transactional
    public void verifyEmail(String tokenValue) {
        AuthActionToken token = requireToken(tokenValue, AuthTokenPurpose.EMAIL_VERIFICATION);
        token.consume(clock.instant());
        token.getUser().verifyEmail(clock.instant());
        auditService.record(null, "EMAIL_VERIFIED", "USER", token.getUser().getId(), "SUCCEEDED");
    }

    @Transactional
    public MessageResponse requestPasswordRecovery(String emailValue) {
        users.findByEmail(UserAccount.normalizeEmail(emailValue))
                .filter(user -> user.getStatus() == md.eduincluziv.user.domain.AccountStatus.ACTIVE)
                .ifPresent(user -> issueEmailToken(user, AuthTokenPurpose.PASSWORD_RESET, PASSWORD_TOKEN_LIFETIME,
                        "Reset your EduIncluziv password", "/account/password-reset"));
        return new MessageResponse(GENERIC_RECOVERY_MESSAGE);
    }

    @Transactional
    public void completePasswordRecovery(String tokenValue, String newPassword) {
        ensurePasswordLength(newPassword);
        AuthActionToken token = requireToken(tokenValue, AuthTokenPurpose.PASSWORD_RESET);
        UserAccount user = users.findForUpdateById(token.getUser().getId()).orElseThrow(this::invalidActionToken);
        token.consume(clock.instant());
        user.changePassword(passwordEncoder.encode(newPassword), clock.instant());
        tokens.deleteUnconsumed(user.getId(), AuthTokenPurpose.PASSWORD_RESET);
        sessionRevocationService.revokeAll(user.getEmail());
        auditService.record(null, "PASSWORD_RESET", "USER", user.getId(), "SUCCEEDED");
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request, String currentSessionId) {
        ensurePasswordLength(request.currentPassword());
        ensurePasswordLength(request.newPassword());
        UserAccount user = users.findForUpdateById(userId)
                .filter(account -> account.getStatus() == md.eduincluziv.user.domain.AccountStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_NOT_ACTIVE",
                        "Account is not active."));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CURRENT_PASSWORD",
                    "The current password is incorrect.");
        }
        user.changePassword(passwordEncoder.encode(request.newPassword()), clock.instant());
        tokens.deleteUnconsumed(user.getId(), AuthTokenPurpose.PASSWORD_RESET);
        sessionRevocationService.revokeOthers(user.getEmail(), currentSessionId);
        auditService.record(user.getId(), "PASSWORD_CHANGED", "USER", user.getId(), "SUCCEEDED");
    }

    @Transactional
    public LoginResponse login(String email, String password, String mfaCode,
                               HttpServletRequest request, HttpServletResponse response) {
        ensurePasswordLength(password);
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(UserAccount.normalizeEmail(email), password));
        } catch (AuthenticationException exception) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect.");
        }
        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
        UserAccount account = users.findForUpdateById(principal.id()).orElseThrow(this::invalidCredentials);
        if (account.getStatus() != md.eduincluziv.user.domain.AccountStatus.ACTIVE
                || account.getRole() != principal.role()
                || !Objects.equals(account.getPasswordHash(), principal.passwordHash())) {
            throw invalidCredentials();
        }

        if (account.isMfaEnabled()) {
            if (mfaCode == null || mfaCode.isBlank()) {
                var challengeSession = request.getSession(true);
                request.changeSessionId();
                challengeSession.setAttribute(MFA_CHALLENGE_USER_ID, account.getId().toString());
                challengeSession.setAttribute(MFA_CHALLENGE_CREATED_AT, clock.instant().toEpochMilli());
                return LoginResponse.mfaChallenge();
            }
            if (!mfaService.verifyLoginCode(account, mfaCode)) {
                throw invalidCredentials();
            }
        }
        authenticateSession(authentication, request, response);
        auditService.record(account.getId(), "LOGIN_SUCCEEDED", "AUTH_SESSION", null, "SUCCEEDED");
        return LoginResponse.authenticated(UserAdministrationService.toResponse(account));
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
        UserAccount account = users.findForUpdateById(userId).orElseThrow(this::invalidCredentials);
        if (account.getStatus() != md.eduincluziv.user.domain.AccountStatus.ACTIVE
                || !account.isMfaEnabled() || !mfaService.verifyLoginCode(account, code)) {
            throw invalidCredentials();
        }
        session.removeAttribute(MFA_CHALLENGE_USER_ID);
        session.removeAttribute(MFA_CHALLENGE_CREATED_AT);
        AuthenticatedUser principal = (AuthenticatedUser) userDetailsService.loadUserByUsername(account.getEmail());
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        authenticateSession(authentication, request, response);
        auditService.record(account.getId(), "LOGIN_SUCCEEDED", "AUTH_SESSION", null, "SUCCEEDED");
        return LoginResponse.authenticated(UserAdministrationService.toResponse(account));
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
        if (authentication.getPrincipal() instanceof AuthenticatedUser principal) {
            authentication = UsernamePasswordAuthenticationToken.authenticated(
                    new AuthenticatedUser(principal.id(), principal.email(), principal.displayName(), "", principal.role()),
                    null,
                    principal.getAuthorities());
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

    private void issueEmailToken(UserAccount user, AuthTokenPurpose purpose, Duration lifetime,
                                 String subject, String path) {
        tokens.deleteUnconsumed(user.getId(), purpose);
        String tokenValue = tokenGenerator.generateToken();
        tokens.save(new AuthActionToken(user, tokenGenerator.sha256(tokenValue), purpose,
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
        String textBody =
                "Open this one-time link to continue. It expires soon and can be used once:\n"
                        + actionUrl;
        String htmlBody = "<p>Open this one-time link to continue. It expires soon and can be used once:</p>"
                + "<p><a href=\"" + HtmlUtils.htmlEscape(actionUrl) + "\">"
                + HtmlUtils.htmlEscape(actionLinkLabel) + "</a>"
                + HtmlUtils.htmlEscape(tokenValue) + "</p>";
        sendAfterCommit(user.getEmail(), subject, textBody, htmlBody);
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

}
