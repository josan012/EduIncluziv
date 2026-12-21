package md.eduincluziv.user.service;

import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.user.api.AccountAuthenticationOperations;
import md.eduincluziv.user.api.AccountStatus;
import md.eduincluziv.user.api.AdministratorBootstrapOperations;
import md.eduincluziv.user.api.CreateUserRequest;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.user.api.UserResponse;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Owns authentication-related account reads and writes without returning credential material. */
@Service
public class AccountAuthenticationService implements AccountAuthenticationOperations, AdministratorBootstrapOperations {

    private final UserAccountRepository users;
    private final UserAccessQuery access;
    private final PasswordEncoder passwordEncoder;
    private final AuditRecorder audit;
    private final Clock clock;

    public AccountAuthenticationService(UserAccountRepository users, UserAccessQuery access,
                                        PasswordEncoder passwordEncoder, AuditRecorder audit, Clock clock) {
        this.users = users;
        this.access = access;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Optional<UserResponse> authenticate(String email, String rawPassword) {
        return users.findForUpdateByEmail(UserAccount.normalizeEmail(email))
                .filter(account -> account.getStatus() == AccountStatus.ACTIVE)
                .filter(account -> rawPassword != null && passwordEncoder.matches(rawPassword, account.getPasswordHash()))
                .map(UserAdministrationService::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserResponse> findByEmail(String email) {
        return users.findByEmail(UserAccount.normalizeEmail(email)).map(UserAdministrationService::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserResponse> findById(UUID userId) {
        return users.findById(userId).map(UserAdministrationService::toResponse);
    }

    @Override
    @Transactional
    public Optional<UserResponse> findForUpdate(UUID userId) {
        return users.findForUpdateById(userId).map(UserAdministrationService::toResponse);
    }

    @Override
    @Transactional
    public Optional<UserResponse> register(String email, String rawPassword, String displayName) {
        String normalizedEmail = UserAccount.normalizeEmail(email);
        if (users.existsByEmail(normalizedEmail)) {
            return Optional.empty();
        }
        UserAccount account = users.save(UserAccount.pendingRegistration(
                normalizedEmail, passwordEncoder.encode(rawPassword), displayName, clock.instant()));
        return Optional.of(UserAdministrationService.toResponse(account));
    }

    @Override
    @Transactional
    public UserResponse invite(UUID administratorId, CreateUserRequest request) {
        access.requireActiveRole(administratorId, Set.of(Role.ADMIN));
        String email = UserAccount.normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED",
                    "An account with this email address already exists.");
        }
        UserAccount account = UserAccount.pendingRegistration(email,
                passwordEncoder.encode(UUID.randomUUID().toString()), request.displayName(), clock.instant());
        account.changeRole(request.role(), clock.instant());
        return UserAdministrationService.toResponse(users.save(account));
    }

    @Override
    @Transactional
    public UserResponse verifyEmail(UUID userId) {
        UserAccount account = users.findForUpdateById(userId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "The requested user was not found."));
        account.verifyEmail(clock.instant());
        return UserAdministrationService.toResponse(account);
    }

    @Override
    @Transactional
    public UserResponse completePasswordRecovery(UUID userId, String newPassword) {
        UserAccount account = users.findForUpdateById(userId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "The requested user was not found."));
        account.changePassword(passwordEncoder.encode(newPassword), clock.instant());
        return UserAdministrationService.toResponse(account);
    }

    @Override
    @Transactional
    public UserResponse changePassword(UUID userId, String currentPassword, String newPassword) {
        UserAccount account = users.findForUpdateById(userId)
                .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_NOT_ACTIVE",
                        "Account is not active."));
        if (!passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CURRENT_PASSWORD",
                    "The current password is incorrect.");
        }
        account.changePassword(passwordEncoder.encode(newPassword), clock.instant());
        return UserAdministrationService.toResponse(account);
    }

    @Override
    @Transactional
    public UserResponse requireActiveForUpdate(UUID userId) {
        return users.findForUpdateById(userId)
                .filter(account -> account.getStatus() == AccountStatus.ACTIVE)
                .map(UserAdministrationService::toResponse)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_NOT_ACTIVE",
                        "Account is not active."));
    }

    @Override
    @Transactional
    public boolean verifyActivePassword(UUID userId, String rawPassword) {
        UserAccount account = users.findForUpdateById(userId)
                .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_NOT_ACTIVE",
                        "Account is not active."));
        return passwordEncoder.matches(rawPassword, account.getPasswordHash());
    }

    @Override
    @Transactional
    public UserResponse setMfaEnabled(UUID userId, boolean enabled) {
        UserAccount account = users.findForUpdateById(userId)
                .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_NOT_ACTIVE",
                        "Account is not active."));
        account.setMfaEnabled(enabled, clock.instant());
        return UserAdministrationService.toResponse(account);
    }

    @Override
    @Transactional
    public void createInitialAdministrator(String email, String password) {
        if (email.isBlank() && password.isBlank()) {
            return;
        }
        if (email.isBlank() || password.isBlank() || password.length() < 12
                || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Initial administrator setup requires a valid email and a 12-72 byte password.");
        }
        String normalizedEmail = UserAccount.normalizeEmail(email);
        if (users.existsByEmail(normalizedEmail)) {
            return;
        }
        UserAccount account = users.save(UserAccount.initialAdministrator(
                normalizedEmail, passwordEncoder.encode(password), "Initial Administrator", clock.instant()));
        audit.record(null, "INITIAL_ADMIN_CREATED", "USER", account.getId(), "SUCCEEDED");
    }
}
