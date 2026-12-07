package md.eduincluziv.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import md.eduincluziv.user.domain.AccountStatus;
import md.eduincluziv.user.domain.Role;

@Entity
@Table(name = "user_accounts")
public class UserAccount {

    @Id
    private UUID id;

    @Column(nullable = false, length = 320)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "role_code", nullable = false, length = 32)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 32)
    private AccountStatus status;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "mfa_enabled", nullable = false)
    private boolean mfaEnabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected UserAccount() {
    }

    private UserAccount(UUID id, String email, String passwordHash, String displayName,
                        Role role, AccountStatus status, Instant emailVerifiedAt, Instant now) {
        this.id = id;
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.displayName = displayName.trim();
        this.role = role;
        this.status = status;
        this.emailVerifiedAt = emailVerifiedAt;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static UserAccount pendingRegistration(String email, String passwordHash, String displayName, Instant now) {
        return new UserAccount(UUID.randomUUID(), email, passwordHash, displayName,
                Role.NO_ROLE, AccountStatus.PENDING_VERIFICATION, null, now);
    }

    public static UserAccount initialAdministrator(String email, String passwordHash, String displayName, Instant now) {
        return new UserAccount(UUID.randomUUID(), email, passwordHash, displayName,
                Role.ADMIN, AccountStatus.ACTIVE, now, now);
    }

    public void verifyEmail(Instant now) {
        if (status == AccountStatus.PENDING_VERIFICATION) {
            status = AccountStatus.ACTIVE;
            emailVerifiedAt = now;
            updatedAt = now;
        }
    }

    public void changePassword(String passwordHash, Instant now) {
        this.passwordHash = passwordHash;
        this.updatedAt = now;
    }

    public void changeRole(Role role, Instant now) {
        this.role = role;
        this.updatedAt = now;
    }

    public void suspend(Instant now) {
        status = AccountStatus.SUSPENDED;
        updatedAt = now;
    }

    public void reactivate(Instant now) {
        if (emailVerifiedAt == null) {
            throw new IllegalStateException("An unverified account cannot be reactivated.");
        }
        status = AccountStatus.ACTIVE;
        updatedAt = now;
    }

    public void setMfaEnabled(boolean enabled, Instant now) {
        mfaEnabled = enabled;
        updatedAt = now;
    }

    public void updateDisplayName(String displayName, Instant now) {
        this.displayName = displayName.trim();
        updatedAt = now;
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public Role getRole() { return role; }
    public AccountStatus getStatus() { return status; }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public boolean isMfaEnabled() { return mfaEnabled; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
