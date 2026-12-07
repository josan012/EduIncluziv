package md.eduincluziv.auth.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.apache.commons.codec.binary.Base32;
import org.junit.jupiter.api.Test;

class TotpServiceTest {

    @Test
    void validatesCurrentTotpCodeAndRejectsMalformedOrIncorrectCodes() throws Exception {
        Instant now = Instant.parse("2026-01-01T12:00:00Z");
        TotpService service = new TotpService(Clock.fixed(now, ZoneOffset.UTC));
        String secret = service.generateSecret();
        byte[] secretBytes = new Base32().decode(secret);
        TimeBasedOneTimePasswordGenerator generator = new TimeBasedOneTimePasswordGenerator();
        SecretKey key = new SecretKeySpec(secretBytes, generator.getAlgorithm());
        String code = String.format("%06d", generator.generateOneTimePassword(key, now));

        assertTrue(service.isValid(secret, code));
        assertFalse(service.isValid(secret, "invalid"));
        assertFalse(service.isValid(secret, "000000".equals(code) ? "000001" : "000000"));
    }
}
