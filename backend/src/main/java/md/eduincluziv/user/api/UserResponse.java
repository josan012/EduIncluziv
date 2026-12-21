package md.eduincluziv.user.api;

import java.time.Instant;
import java.util.UUID;

/** Credential-free account projection used by User and authentication REST responses. */
public record UserResponse(
        UUID id,
        String email,
        String displayName,
        Role role,
        AccountStatus status,
        Instant emailVerifiedAt,
        boolean mfaEnabled,
        Instant createdAt) {
}
