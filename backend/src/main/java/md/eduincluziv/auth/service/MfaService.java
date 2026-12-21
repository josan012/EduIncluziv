package md.eduincluziv.auth.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.auth.domain.MfaCredentialStatus;
import md.eduincluziv.auth.dto.MfaConfirmationResponse;
import md.eduincluziv.auth.dto.MfaEnrollmentResponse;
import md.eduincluziv.auth.entity.MfaCredential;
import md.eduincluziv.auth.entity.MfaRecoveryCode;
import md.eduincluziv.auth.repository.MfaCredentialRepository;
import md.eduincluziv.auth.repository.MfaRecoveryCodeRepository;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.user.domain.AccountStatus;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MfaService {

    private static final int RECOVERY_CODE_COUNT = 10;

    private final UserAccountRepository users;
    private final MfaCredentialRepository credentials;
    private final MfaRecoveryCodeRepository recoveryCodes;
    private final MfaSecretCipher cipher;
    private final TotpService totpService;
    private final TokenGenerator tokenGenerator;
    private final PasswordEncoder passwordEncoder;
    private final AuditRecorder auditService;
    private final Clock clock;

    public MfaService(UserAccountRepository users, MfaCredentialRepository credentials,
                      MfaRecoveryCodeRepository recoveryCodes, MfaSecretCipher cipher,
                      TotpService totpService, TokenGenerator tokenGenerator,
                      PasswordEncoder passwordEncoder, AuditRecorder auditService, Clock clock) {
        this.users = users;
        this.credentials = credentials;
        this.recoveryCodes = recoveryCodes;
        this.cipher = cipher;
        this.totpService = totpService;
        this.tokenGenerator = tokenGenerator;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public MfaEnrollmentResponse beginEnrollment(UserAccount user) {
        user = requireActiveUser(user.getId());
        if (!cipher.isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "MFA_NOT_CONFIGURED",
                    "Two-factor enrollment is unavailable. Contact the administrator.");
        }
        if (user.isMfaEnabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "MFA_ALREADY_ENABLED", "Two-factor authentication is already enabled.");
        }
        String secret = totpService.generateSecret();
        String ciphertext = cipher.encrypt(secret);
        MfaCredential credential = credentials.findByUserId(user.getId()).orElse(null);
        if (credential == null) {
            credentials.save(new MfaCredential(user, ciphertext, clock.instant()));
        } else {
            credential.replacePendingSecret(ciphertext, clock.instant());
        }
        auditService.record(user.getId(), "MFA_ENROLLMENT_STARTED", "USER", user.getId(), "SUCCEEDED");
        return new MfaEnrollmentResponse(totpService.provisioningUri(user.getEmail(), secret));
    }

    @Transactional
    public MfaConfirmationResponse confirmEnrollment(UserAccount user, String code) {
        user = requireActiveUser(user.getId());
        MfaCredential credential = credentials.findForUpdateByUserId(user.getId()).orElseThrow(() ->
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
        user.setMfaEnabled(true, clock.instant());
        recoveryCodes.deleteAllByUserId(user.getId());
        List<String> oneTimeCodes = new ArrayList<>(RECOVERY_CODE_COUNT);
        for (int index = 0; index < RECOVERY_CODE_COUNT; index++) {
            String recoveryCode = tokenGenerator.generateRecoveryCode();
            oneTimeCodes.add(recoveryCode);
            recoveryCodes.save(new MfaRecoveryCode(user, tokenGenerator.sha256(recoveryCode), clock.instant()));
        }
        auditService.record(user.getId(), "MFA_ENABLED", "USER", user.getId(), "SUCCEEDED");
        return new MfaConfirmationResponse(true, List.copyOf(oneTimeCodes));
    }

    @Transactional
    public boolean verifyLoginCode(UserAccount user, String code) {
        user = requireActiveUser(user.getId());
        if (code == null || code.isBlank()) {
            return false;
        }
        MfaCredential credential = credentials.findForUpdateByUserId(user.getId())
                .filter(item -> item.getStatus() == MfaCredentialStatus.ACTIVE)
                .orElseThrow(() -> invalidMfaCode());
        var matchingStep = totpService.matchingStep(cipher.decrypt(credential.getSecretCiphertext()), code);
        if (matchingStep.isPresent()) {
            return credential.acceptTotpStep(matchingStep.getAsLong());
        }
        String codeHash = tokenGenerator.sha256(code.trim().toUpperCase());
        return recoveryCodes.findAllByUserIdAndUsedAtIsNull(user.getId()).stream()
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
    public void disable(UserAccount user, String currentPassword, String code) {
        user = requireActiveUser(user.getId());
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash()) || !verifyLoginCode(user, code)) {
            throw invalidMfaCode();
        }
        credentials.deleteByUserId(user.getId());
        recoveryCodes.deleteAllByUserId(user.getId());
        user.setMfaEnabled(false, clock.instant());
        auditService.record(user.getId(), "MFA_DISABLED", "USER", user.getId(), "SUCCEEDED");
    }

    private ApiException invalidMfaCode() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "MFA_CODE_INVALID", "The supplied authentication code is invalid.");
    }

    private UserAccount requireActiveUser(java.util.UUID userId) {
        return users.findForUpdateById(userId)
                .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_NOT_ACTIVE",
                        "Account is not active."));
    }
}
