package md.eduincluziv.user.api;

import java.util.Optional;
import java.util.UUID;

/** Narrow User-owned account operations used by authentication orchestration and its trusted adapter. */
public interface AccountAuthenticationOperations {

    /** Returns an account only when credentials are correct and the account is active. */
    Optional<UserResponse> authenticate(String email, String rawPassword);

    Optional<UserResponse> findByEmail(String email);

    Optional<UserResponse> findById(UUID userId);

    /** Locks the account row for the caller's transaction and returns a credential-free snapshot. */
    Optional<UserResponse> findForUpdate(UUID userId);

    /** Creates an unverified NO_ROLE account, returning empty when its email already exists. */
    Optional<UserResponse> register(String email, String rawPassword, String displayName);

    /** Creates an administrator invitation after rechecking the current administrator in User. */
    UserResponse invite(UUID administratorId, CreateUserRequest request);

    UserResponse verifyEmail(UUID userId);

    /** Resets a password from a valid one-time recovery workflow, including for suspended accounts. */
    UserResponse completePasswordRecovery(UUID userId, String newPassword);

    UserResponse changePassword(UUID userId, String currentPassword, String newPassword);

    UserResponse requireActiveForUpdate(UUID userId);

    boolean verifyActivePassword(UUID userId, String rawPassword);

    UserResponse setMfaEnabled(UUID userId, boolean enabled);
}
