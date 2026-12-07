package md.eduincluziv.auth.service;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import java.time.Clock;
import java.time.Instant;
import java.util.OptionalLong;
import org.apache.commons.codec.binary.Base32;
import org.springframework.stereotype.Service;

@Service
public class TotpService {

    private static final String ISSUER = "EduIncluziv";
    private final TimeBasedOneTimePasswordGenerator generator;
    private final Clock clock;

    public TotpService(Clock clock) {
        this.clock = clock;
        this.generator = new TimeBasedOneTimePasswordGenerator();
    }

    public String generateSecret() {
        try {
            KeyGenerator keyGenerator = KeyGenerator.getInstance(generator.getAlgorithm());
            keyGenerator.init(Mac.getInstance(generator.getAlgorithm()).getMacLength() * 8);
            return new Base32().encodeToString(keyGenerator.generateKey().getEncoded()).replace("=", "");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("TOTP key generation is unavailable.", exception);
        }
    }

    public String provisioningUri(String email, String secret) {
        String label = URLEncoder.encode(ISSUER + ":" + email, StandardCharsets.UTF_8);
        return "otpauth://totp/" + label + "?secret=" + secret + "&issuer=" + ISSUER
                + "&algorithm=SHA1&digits=6&period=30";
    }

    public boolean isValid(String secret, String code) {
        return matchingStep(secret, code).isPresent();
    }

    public OptionalLong matchingStep(String secret, String code) {
        if (code == null || !code.matches("[0-9]{6}")) {
            return OptionalLong.empty();
        }
        byte[] secretBytes = new Base32().decode(secret);
        javax.crypto.SecretKey key = new javax.crypto.spec.SecretKeySpec(secretBytes, generator.getAlgorithm());
        int suppliedCode = Integer.parseInt(code);
        Instant now = clock.instant();
        long matchingStep = Long.MIN_VALUE;
        for (int offset = -1; offset <= 1; offset++) {
            Instant candidateTime = now.plus(generator.getTimeStep().multipliedBy(offset));
            try {
                if (generator.validateOneTimePassword(key, candidateTime, suppliedCode)) {
                    matchingStep = Math.max(matchingStep,
                            candidateTime.getEpochSecond() / generator.getTimeStep().getSeconds());
                }
            } catch (InvalidKeyException exception) {
                throw new IllegalStateException("TOTP key is invalid.", exception);
            }
        }
        return matchingStep == Long.MIN_VALUE ? OptionalLong.empty() : OptionalLong.of(matchingStep);
    }
}
