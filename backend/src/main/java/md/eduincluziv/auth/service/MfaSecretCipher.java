package md.eduincluziv.auth.service;

import org.apache.commons.codec.binary.Hex;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Component;

@Component
public class MfaSecretCipher {

    private final String encryptionSecret;
    private final String encryptionSalt;

    public MfaSecretCipher(
            org.springframework.core.env.Environment environment) {
        this.encryptionSecret = environment.getProperty("app.security.mfa.encryption-secret", "");
        this.encryptionSalt = environment.getProperty("app.security.mfa.encryption-salt", "");
    }

    public String encrypt(String value) {
        return encryptor().encrypt(value);
    }

    public String decrypt(String value) {
        return encryptor().decrypt(value);
    }

    public boolean isConfigured() {
        return !encryptionSecret.isBlank() && !encryptionSalt.isBlank();
    }

    private TextEncryptor encryptor() {
        if (encryptionSecret.isBlank() || encryptionSalt.isBlank()) {
            throw new IllegalStateException("MFA secret encryption is not configured.");
        }
        byte[] salt;
        try {
            salt = Hex.decodeHex(encryptionSalt);
        } catch (org.apache.commons.codec.DecoderException | IllegalArgumentException exception) {
            throw new IllegalStateException("MFA encryption salt must be hexadecimal.", exception);
        }
        if (salt.length != 8) {
            throw new IllegalStateException("MFA encryption salt must contain 8 bytes.");
        }
        return Encryptors.delux(encryptionSecret, encryptionSalt);
    }
}
