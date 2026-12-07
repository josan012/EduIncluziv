package md.eduincluziv.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@Profile({"dev", "test"})
public class DevelopmentSecurityConfiguration {

    @Bean
    @Order(1)
    SecurityFilterChain developmentSecurityFilterChain(HttpSecurity http,
                                                       CookieCsrfTokenRepository csrfRepository,
                                                       CorsConfigurationSource corsConfigurationSource,
                                                       SecurityContextRepository securityContextRepository,
                                                       SecurityProblemWriter problemWriter,
                                                       AuthRateLimitFilter rateLimitFilter) throws Exception {
        return SecurityHttpConfiguration.create(http, csrfRepository, corsConfigurationSource,
                securityContextRepository, problemWriter, rateLimitFilter, true);
    }
}
