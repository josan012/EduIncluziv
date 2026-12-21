package md.eduincluziv.auth.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.OptionalLong;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.auth.domain.MfaCredentialStatus;
import md.eduincluziv.auth.entity.MfaCredential;
import md.eduincluziv.auth.repository.MfaCredentialRepository;
import md.eduincluziv.auth.repository.MfaRecoveryCodeRepository;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class MfaServiceTest {

    @Test
    void enrollmentPersistsMfaFlagOnTheManagedLockedAccount() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccountRepository users = mock(UserAccountRepository.class);
        MfaCredentialRepository credentials = mock(MfaCredentialRepository.class);
        MfaRecoveryCodeRepository recoveryCodes = mock(MfaRecoveryCodeRepository.class);
        MfaSecretCipher cipher = mock(MfaSecretCipher.class);
        TotpService totp = mock(TotpService.class);
        TokenGenerator tokens = mock(TokenGenerator.class);
        UserAccount managed = UserAccount.initialAdministrator("user@example.org", "hash", "User", now);
        UserAccount detached = UserAccount.initialAdministrator("user@example.org", "hash", "User", now);
        ReflectionTestUtils.setField(detached, "id", managed.getId());
        MfaCredential credential = new MfaCredential(managed, "encrypted-secret", now);

        when(users.findForUpdateById(managed.getId())).thenReturn(Optional.of(managed));
        when(credentials.findForUpdateByUserId(managed.getId())).thenReturn(Optional.of(credential));
        when(cipher.decrypt("encrypted-secret")).thenReturn("totp-secret");
        when(totp.matchingStep("totp-secret", "123456")).thenReturn(OptionalLong.of(500));
        when(tokens.generateRecoveryCode()).thenReturn("RECOVERY-CODE");
        when(tokens.sha256("RECOVERY-CODE")).thenReturn("recovery-hash");
        MfaService service = new MfaService(users, credentials, recoveryCodes, cipher, totp, tokens,
                mock(PasswordEncoder.class), mock(AuditRecorder.class), Clock.fixed(now, ZoneOffset.UTC));

        service.confirmEnrollment(detached, "123456");

        assertTrue(managed.isMfaEnabled());
        assertFalse(detached.isMfaEnabled());
        org.junit.jupiter.api.Assertions.assertEquals(MfaCredentialStatus.ACTIVE, credential.getStatus());
    }
}
