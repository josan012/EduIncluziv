package md.eduincluziv.user.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.Instant;
import md.eduincluziv.user.domain.AccountStatus;
import md.eduincluziv.user.domain.Role;
import org.junit.jupiter.api.Test;

class UserAccountTest {

    private final Instant now = Instant.parse("2026-01-01T12:00:00Z");

    @Test
    void registrationsStartUnverifiedAndWithoutProfessionalRole() {
        UserAccount user = UserAccount.pendingRegistration(" USER@EXAMPLE.ORG ", "hash", "User", now);

        assertEquals("user@example.org", user.getEmail());
        assertEquals(Role.NO_ROLE, user.getRole());
        assertEquals(AccountStatus.PENDING_VERIFICATION, user.getStatus());
        assertEquals(null, user.getEmailVerifiedAt());
    }

    @Test
    void emailVerificationActivatesTheAccountWithoutGrantingARole() {
        UserAccount user = UserAccount.pendingRegistration("user@example.org", "hash", "User", now);

        user.verifyEmail(now.plusSeconds(10));

        assertEquals(AccountStatus.ACTIVE, user.getStatus());
        assertEquals(Role.NO_ROLE, user.getRole());
        assertNotNull(user.getEmailVerifiedAt());
    }
}
