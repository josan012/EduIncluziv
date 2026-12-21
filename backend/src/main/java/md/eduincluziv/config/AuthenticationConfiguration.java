package md.eduincluziv.config;

import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.security.UserAccountAuthenticationProvider;
import md.eduincluziv.user.api.AccountAuthenticationOperations;
import md.eduincluziv.user.api.AccountStatus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class AuthenticationConfiguration {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    AuthenticationProvider accountAuthenticationProvider(AccountAuthenticationOperations accounts) {
        return new UserAccountAuthenticationProvider(accounts);
    }

    @Bean
    UserDetailsService userDetailsService(AccountAuthenticationOperations accounts) {
        return email -> accounts.findByEmail(email)
                .map(account -> {
                    if (account.status() != AccountStatus.ACTIVE) {
                        throw new DisabledException("Account is not active.");
                    }
                    return new AuthenticatedUser(account.id(), account.email(), account.displayName(), "", account.role());
                })
                .orElseThrow(() -> new UsernameNotFoundException("Account not found."));
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationProvider accountAuthenticationProvider) {
        return new ProviderManager(accountAuthenticationProvider);
    }
}
