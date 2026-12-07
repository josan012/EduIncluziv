package md.eduincluziv.user.dto;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.user.domain.AccountStatus;
import md.eduincluziv.user.domain.Role;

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
