package md.eduincluziv.config;

import java.util.Locale;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.AccountStatus;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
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
    UserDetailsService userDetailsService(UserAccountRepository repository) {
        return email -> repository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .map(account -> {
                    if (account.getStatus() != AccountStatus.ACTIVE) {
                        throw new DisabledException("Account is not active.");
                    }
                    return AuthenticatedUser.from(account);
                })
                .orElseThrow(() -> new UsernameNotFoundException("Account not found."));
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }
}
