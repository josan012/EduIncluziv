package md.eduincluziv.auth.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MfaCredentialTest {

    @Test
    void acceptsTotpStepsOnlyOnceAndRequiresMonotonicProgress() {
        MfaCredential credential = new MfaCredential(UUID.randomUUID(), "ciphertext", Instant.EPOCH);

        assertTrue(credential.acceptTotpStep(100));
        assertFalse(credential.acceptTotpStep(100));
        assertFalse(credential.acceptTotpStep(99));
        assertTrue(credential.acceptTotpStep(101));
    }
}
