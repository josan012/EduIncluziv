package md.eduincluziv.auth.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.auth.domain.MfaCredentialStatus;
import md.eduincluziv.auth.dto.MfaConfirmationResponse;
import md.eduincluziv.auth.dto.MfaEnrollmentResponse;
import md.eduincluziv.auth.entity.MfaCredential;
import md.eduincluziv.auth.entity.MfaRecoveryCode;
import md.eduincluziv.auth.repository.MfaCredentialRepository;
import md.eduincluziv.auth.repository.MfaRecoveryCodeRepository;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.user.api.AccountAuthenticationOperations;
import md.eduincluziv.user.api.UserResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MfaService {

    private static final int RECOVERY_CODE_COUNT = 10;

    private final AccountAuthenticationOperations accounts;
    private final MfaCredentialRepository credentials;
    private final MfaRecoveryCodeRepository recoveryCodes;
    private final MfaSecretCipher cipher;
    private final TotpService totpService;
    private final TokenGenerator tokenGenerator;
    private final AuditRecorder audit;
    private final Clock clock;

    public MfaService(AccountAuthenticationOperations accounts, MfaCredentialRepository credentials,
                      MfaRecoveryCodeRepository recoveryCodes, MfaSecretCipher cipher,
                      TotpService totpService, TokenGenerator tokenGenerator,
                      AuditRecorder audit, Clock clock) {
        this.accounts = accounts;
        this.credentials = credentials;
        this.recoveryCodes = recoveryCodes;
        this.cipher = cipher;
        this.totpService = totpService;
        this.tokenGenerator = tokenGenerator;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public MfaEnrollmentResponse beginEnrollment(UUID userId) {
        UserResponse user = requireActiveUser(userId);
        if (!cipher.isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "MFA_NOT_CONFIGURED",
                    "Two-factor enrollment is unavailable. Contact the administrator.");
        }
        if (user.mfaEnabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "MFA_ALREADY_ENABLED", "Two-factor authentication is already enabled.");
        }
        String secret = totpService.generateSecret();
        String ciphertext = cipher.encrypt(secret);
        MfaCredential credential = credentials.findByUserId(user.id()).orElse(null);
        if (credential == null) {
            credentials.save(new MfaCredential(user.id(), ciphertext, clock.instant()));
        } else {
            credential.replacePendingSecret(ciphertext, clock.instant());
        }
        audit.record(user.id(), "MFA_ENROLLMENT_STARTED", "USER", user.id(), "SUCCEEDED");
        return new MfaEnrollmentResponse(totpService.provisioningUri(user.email(), secret));
    }

    @Transactional
    public MfaConfirmationResponse confirmEnrollment(UUID userId, String code) {
        UserResponse user = requireActiveUser(userId);
        MfaCredential credential = credentials.findForUpdateByUserId(user.id()).orElseThrow(() ->
                new ApiException(HttpStatus.CONFLICT, "MFA_ENROLLMENT_REQUIRED", "Start two-factor enrollment first."));
        if (credential.getStatus() != MfaCredentialStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "MFA_ALREADY_ENABLED", "Two-factor authentication is already enabled.");
        }
        String secret = cipher.decrypt(credential.getSecretCiphertext());
        var matchingStep = totpService.matchingStep(secret, code);
        if (matchingStep.isEmpty() || !credential.acceptTotpStep(matchingStep.getAsLong())) {
            throw invalidMfaCode();
        }

        credential.confirm(clock.instant());
        accounts.setMfaEnabled(user.id(), true);
        recoveryCodes.deleteAllByUserId(user.id());
        List<String> oneTimeCodes = new ArrayList<>(RECOVERY_CODE_COUNT);
        for (int index = 0; index < RECOVERY_CODE_COUNT; index++) {
            String recoveryCode = tokenGenerator.generateRecoveryCode();
            oneTimeCodes.add(recoveryCode);
            recoveryCodes.save(new MfaRecoveryCode(user.id(), tokenGenerator.sha256(recoveryCode), clock.instant()));
        }
        audit.record(user.id(), "MFA_ENABLED", "USER", user.id(), "SUCCEEDED");
        return new MfaConfirmationResponse(true, List.copyOf(oneTimeCodes));
    }

    @Transactional
    public boolean verifyLoginCode(UUID userId, String code) {
        UserResponse user = requireActiveUser(userId);
        if (code == null || code.isBlank()) {
            return false;
        }
        MfaCredential credential = credentials.findForUpdateByUserId(user.id())
                .filter(item -> item.getStatus() == MfaCredentialStatus.ACTIVE)
                .orElseThrow(this::invalidMfaCode);
        var matchingStep = totpService.matchingStep(cipher.decrypt(credential.getSecretCiphertext()), code);
        if (matchingStep.isPresent()) {
            return credential.acceptTotpStep(matchingStep.getAsLong());
        }
        String codeHash = tokenGenerator.sha256(code.trim().toUpperCase());
        return recoveryCodes.findAllByUserIdAndUsedAtIsNull(user.id()).stream()
                .filter(recoveryCode -> recoveryCode.getUsedAt() == null)
                .filter(recoveryCode -> java.security.MessageDigest.isEqual(
                        recoveryCode.getCodeHash().getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                        codeHash.getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
                .findFirst()
                .map(recoveryCode -> {
                    recoveryCode.markUsed(clock.instant());
                    return true;
                })
                .orElse(false);
    }

    @Transactional
    public void disable(UUID userId, String currentPassword, String code) {
        UserResponse user = requireActiveUser(userId);
        if (!accounts.verifyActivePassword(user.id(), currentPassword) || !verifyLoginCode(user.id(), code)) {
            throw invalidMfaCode();
        }
        credentials.deleteByUserId(user.id());
        recoveryCodes.deleteAllByUserId(user.id());
        accounts.setMfaEnabled(user.id(), false);
        audit.record(user.id(), "MFA_DISABLED", "USER", user.id(), "SUCCEEDED");
    }

    private ApiException invalidMfaCode() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "MFA_CODE_INVALID", "The supplied authentication code is invalid.");
    }

    private UserResponse requireActiveUser(UUID userId) {
        return accounts.requireActiveForUpdate(userId);
    }
}
