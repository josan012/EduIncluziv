package md.eduincluziv.auth.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import md.eduincluziv.user.entity.UserAccount;
import org.junit.jupiter.api.Test;

class MfaCredentialTest {

    @Test
    void acceptsTotpStepsOnlyOnceAndRequiresMonotonicProgress() {
        UserAccount user = UserAccount.initialAdministrator("admin@example.org", "hash", "Admin", Instant.EPOCH);
        MfaCredential credential = new MfaCredential(user, "ciphertext", Instant.EPOCH);

        assertTrue(credential.acceptTotpStep(100));
        assertFalse(credential.acceptTotpStep(100));
        assertFalse(credential.acceptTotpStep(99));
        assertTrue(credential.acceptTotpStep(101));
    }
}
