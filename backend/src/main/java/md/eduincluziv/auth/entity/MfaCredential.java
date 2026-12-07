package md.eduincluziv.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.auth.domain.MfaCredentialStatus;
import md.eduincluziv.user.entity.UserAccount;

@Entity
@Table(name = "mfa_credentials")
public class MfaCredential {

    @Id
    private UUID id;

    @OneToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserAccount user;

    @Column(name = "secret_ciphertext", nullable = false, columnDefinition = "TEXT")
    private String secretCiphertext;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private MfaCredentialStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "last_used_totp_step")
    private Long lastUsedTotpStep;

    protected MfaCredential() {
    }

    public MfaCredential(UserAccount user, String ciphertext, Instant now) {
        this.id = UUID.randomUUID();
        this.user = user;
        this.secretCiphertext = ciphertext;
        this.status = MfaCredentialStatus.PENDING;
        this.createdAt = now;
    }

    public void replacePendingSecret(String ciphertext, Instant now) {
        if (status == MfaCredentialStatus.PENDING) {
            secretCiphertext = ciphertext;
            createdAt = now;
        }
    }

    public void confirm(Instant now) {
        status = MfaCredentialStatus.ACTIVE;
        confirmedAt = now;
    }

    public boolean acceptTotpStep(long step) {
        if (lastUsedTotpStep != null && step <= lastUsedTotpStep) {
            return false;
        }
        lastUsedTotpStep = step;
        return true;
    }

    public String getSecretCiphertext() { return secretCiphertext; }
    public MfaCredentialStatus getStatus() { return status; }
    public UserAccount getUser() { return user; }
    public Long getLastUsedTotpStep() { return lastUsedTotpStep; }
}
