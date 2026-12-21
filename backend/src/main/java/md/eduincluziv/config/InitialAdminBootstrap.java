package md.eduincluziv.config;

import java.time.Clock;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class InitialAdminBootstrap implements ApplicationRunner {

    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditRecorder auditService;
    private final Clock clock;
    private final String initialEmail;
    private final String initialPassword;

    public InitialAdminBootstrap(UserAccountRepository users, PasswordEncoder passwordEncoder,
                                 AuditRecorder auditService, Clock clock,
                                 @Value("${INITIAL_ADMIN_EMAIL:}") String initialEmail,
                                 @Value("${INITIAL_ADMIN_PASSWORD:}") String initialPassword) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.clock = clock;
        this.initialEmail = initialEmail;
        this.initialPassword = initialPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (initialEmail.isBlank() && initialPassword.isBlank()) {
            return;
        }
        if (initialEmail.isBlank() || initialPassword.isBlank() || initialPassword.length() < 12
                || initialPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Initial administrator setup requires a valid email and a 12-72 byte password.");
        }
        String normalizedEmail = UserAccount.normalizeEmail(initialEmail);
        if (users.existsByEmail(normalizedEmail)) {
            return;
        }
        UserAccount administrator = users.save(UserAccount.initialAdministrator(
                normalizedEmail, passwordEncoder.encode(initialPassword), "Initial Administrator", clock.instant()));
        auditService.record(null, "INITIAL_ADMIN_CREATED", "USER", administrator.getId(), "SUCCEEDED");
    }
}
