package md.eduincluziv.config;

import md.eduincluziv.user.api.AdministratorBootstrapOperations;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class InitialAdminBootstrap implements ApplicationRunner {

    private final AdministratorBootstrapOperations accounts;
    private final String initialEmail;
    private final String initialPassword;

    public InitialAdminBootstrap(AdministratorBootstrapOperations accounts,
                                 @Value("${INITIAL_ADMIN_EMAIL:}") String initialEmail,
                                 @Value("${INITIAL_ADMIN_PASSWORD:}") String initialPassword) {
        this.accounts = accounts;
        this.initialEmail = initialEmail;
        this.initialPassword = initialPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        accounts.createInitialAdministrator(initialEmail, initialPassword);
    }
}
