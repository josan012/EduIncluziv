package md.eduincluziv.auth.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import md.eduincluziv.auth.domain.MfaCredentialStatus;
import md.eduincluziv.auth.entity.MfaCredential;
import md.eduincluziv.auth.entity.MfaRecoveryCode;
import md.eduincluziv.auth.repository.MfaCredentialRepository;
import md.eduincluziv.auth.repository.MfaRecoveryCodeRepository;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.user.api.AccountAuthenticationOperations;
import md.eduincluziv.user.api.AccountStatus;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserResponse;
import org.junit.jupiter.api.Test;

class MfaServiceTest {

    @Test
    void disablingMfaRequiresPasswordAndTotpAndClearsStoredCodes() {
        UUID userId = UUID.randomUUID();
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        MfaCredentialRepository credentials = mock(MfaCredentialRepository.class);
        MfaRecoveryCodeRepository recoveryCodes = mock(MfaRecoveryCodeRepository.class);
        MfaSecretCipher cipher = mock(MfaSecretCipher.class);
        TotpService totp = mock(TotpService.class);
        UserResponse user = new UserResponse(userId, "user@example.org", "User", Role.PSYCHOLOGIST,
                AccountStatus.ACTIVE, Instant.EPOCH, true, Instant.EPOCH);
        MfaCredential credential = new MfaCredential(userId, "ciphertext", Instant.EPOCH);
        credential.confirm(Instant.EPOCH);
        when(accounts.requireActiveForUpdate(userId)).thenReturn(user);
        when(accounts.verifyActivePassword(userId, "current-fictional-password")).thenReturn(true);
        when(credentials.findForUpdateByUserId(userId)).thenReturn(Optional.of(credential));
        when(cipher.decrypt("ciphertext")).thenReturn("secret");
        when(totp.matchingStep("secret", "123456")).thenReturn(OptionalLong.of(101));
        MfaService service = new MfaService(accounts, credentials, recoveryCodes, cipher, totp,
                mock(TokenGenerator.class), mock(AuditRecorder.class),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

        service.disable(userId, "current-fictional-password", "123456");

        verify(credentials).deleteByUserId(userId);
        verify(recoveryCodes).deleteAllByUserId(userId);
        verify(accounts).setMfaEnabled(userId, false);
    }

    @Test
    void refusesMfaDisableWhenCurrentPasswordIsIncorrect() {
        UUID userId = UUID.randomUUID();
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        MfaCredentialRepository credentials = mock(MfaCredentialRepository.class);
        MfaRecoveryCodeRepository recoveryCodes = mock(MfaRecoveryCodeRepository.class);
        when(accounts.requireActiveForUpdate(userId)).thenReturn(new UserResponse(userId, "user@example.org", "User",
                Role.PSYCHOLOGIST, AccountStatus.ACTIVE, Instant.EPOCH, true, Instant.EPOCH));
        when(accounts.verifyActivePassword(userId, "wrong-fictional-password")).thenReturn(false);
        MfaService service = new MfaService(accounts, credentials, recoveryCodes, mock(MfaSecretCipher.class),
                mock(TotpService.class), mock(TokenGenerator.class), mock(AuditRecorder.class),
                Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.disable(
                userId, "wrong-fictional-password", "123456"))
                .isInstanceOf(md.eduincluziv.common.exception.ApiException.class)
                .hasMessage("The supplied authentication code is invalid.");

        verify(credentials, never()).deleteByUserId(userId);
        verify(recoveryCodes, never()).deleteAllByUserId(userId);
        verify(accounts, never()).setMfaEnabled(userId, false);
    }

    @Test
    void recoveryCodeCanBeUsedOnlyOnceAfterTotpDoesNotMatch() {
        UUID userId = UUID.randomUUID();
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        MfaCredentialRepository credentials = mock(MfaCredentialRepository.class);
        MfaRecoveryCodeRepository recoveryCodes = mock(MfaRecoveryCodeRepository.class);
        MfaSecretCipher cipher = mock(MfaSecretCipher.class);
        TotpService totp = mock(TotpService.class);
        TokenGenerator tokens = mock(TokenGenerator.class);
        when(accounts.requireActiveForUpdate(userId)).thenReturn(new UserResponse(userId, "user@example.org", "User",
                Role.PSYCHOLOGIST, AccountStatus.ACTIVE, Instant.EPOCH, true, Instant.EPOCH));
        MfaCredential credential = new MfaCredential(userId, "ciphertext", Instant.EPOCH);
        credential.confirm(Instant.EPOCH);
        when(credentials.findForUpdateByUserId(userId)).thenReturn(Optional.of(credential));
        when(cipher.decrypt("ciphertext")).thenReturn("secret");
        when(totp.matchingStep("secret", "ABCD-EFGH-IJKL-MNOP")).thenReturn(OptionalLong.empty());
        when(tokens.sha256("ABCD-EFGH-IJKL-MNOP")).thenReturn("hashed-code");
        MfaRecoveryCode code = new MfaRecoveryCode(userId, "hashed-code", Instant.EPOCH);
        when(recoveryCodes.findAllByUserIdAndUsedAtIsNull(userId)).thenReturn(java.util.List.of(code));
        MfaService service = new MfaService(accounts, credentials, recoveryCodes, cipher, totp, tokens,
                mock(AuditRecorder.class), Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

        assertTrue(service.verifyLoginCode(userId, "ABCD-EFGH-IJKL-MNOP"));
        org.junit.jupiter.api.Assertions.assertFalse(service.verifyLoginCode(userId, "ABCD-EFGH-IJKL-MNOP"));
        org.assertj.core.api.Assertions.assertThat(code.getUsedAt()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void enrollmentPersistsMfaFlagOnTheUserOwnerAndIssuesRecoveryCodes() {
        UUID userId = UUID.randomUUID();
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        MfaCredentialRepository credentials = mock(MfaCredentialRepository.class);
        MfaRecoveryCodeRepository recoveryCodes = mock(MfaRecoveryCodeRepository.class);
        MfaSecretCipher cipher = mock(MfaSecretCipher.class);
        TotpService totp = mock(TotpService.class);
        TokenGenerator tokens = mock(TokenGenerator.class);
        when(accounts.requireActiveForUpdate(userId)).thenReturn(account(userId));
        MfaCredential credential = new MfaCredential(userId, "ciphertext", Instant.EPOCH);
        when(credentials.findForUpdateByUserId(userId)).thenReturn(Optional.of(credential));
        when(cipher.decrypt("ciphertext")).thenReturn("secret");
        when(totp.matchingStep("secret", "123456")).thenReturn(OptionalLong.of(100));
        when(tokens.generateRecoveryCode()).thenReturn("ABCD-EFGH-IJKL-MNOP");
        when(tokens.sha256("ABCD-EFGH-IJKL-MNOP")).thenReturn("hashed-code");

        MfaService service = new MfaService(accounts, credentials, recoveryCodes, cipher, totp, tokens,
                mock(AuditRecorder.class), Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        var response = service.confirmEnrollment(userId, "123456");

        assertTrue(response.enabled());
        assertTrue(credential.getStatus() == MfaCredentialStatus.ACTIVE);
        verify(accounts).setMfaEnabled(userId, true);
        verify(recoveryCodes).deleteAllByUserId(userId);
        verify(recoveryCodes, org.mockito.Mockito.times(10)).save(org.mockito.ArgumentMatchers.any());
    }

    private static UserResponse account(UUID id) {
        return new UserResponse(id, "user@example.org", "User", Role.PSYCHOLOGIST, AccountStatus.ACTIVE,
                Instant.EPOCH, false, Instant.EPOCH);
    }
}
