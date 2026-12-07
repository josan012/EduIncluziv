package md.eduincluziv.security;

import java.net.URI;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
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
@Profile("!dev & !test")
public class RestrictiveSecurityConfiguration {

    public RestrictiveSecurityConfiguration(
            @Value("${SESSION_COOKIE_SECURE:true}") boolean secureSessionCookie,
            @Value("${app.security.allowed-origins}") String allowedOrigins,
            @Value("${debug:false}") boolean debugLogging,
            @Value("${logging.level.root:INFO}") String rootLogLevel,
            @Value("${logging.level.org.springframework.web:INFO}") String springWebLogLevel,
            @Value("${logging.level.org.hibernate.SQL:WARN}") String hibernateSqlLogLevel,
            @Value("${logging.level.org.hibernate.orm.jdbc.bind:WARN}") String hibernateBindLogLevel) {
        if (!secureSessionCookie) {
            throw new IllegalStateException("Secure session cookies are required outside dev and test profiles.");
        }
        boolean invalidOrigin = allowedOrigins == null || allowedOrigins.isBlank()
                || Arrays.stream(allowedOrigins.split(","))
                        .map(String::trim)
                        .anyMatch(origin -> !isSecureOrigin(origin));
        if (invalidOrigin) {
            throw new IllegalStateException("Production CORS origins must be explicit HTTPS origins.");
        }
        if (debugLogging || isVerbose(rootLogLevel) || isVerbose(springWebLogLevel)
                || isVerbose(hibernateSqlLogLevel) || isVerbose(hibernateBindLogLevel)) {
            throw new IllegalStateException("Spring Boot debug logging is disabled outside dev and test profiles.");
        }
    }

    private boolean isVerbose(String level) {
        return "DEBUG".equalsIgnoreCase(level) || "TRACE".equalsIgnoreCase(level);
    }

    private boolean isSecureOrigin(String value) {
        try {
            URI origin = URI.create(value);
            String path = origin.getRawPath();
            return "https".equalsIgnoreCase(origin.getScheme())
                    && origin.getHost() != null
                    && !origin.getHost().contains("*")
                    && origin.getUserInfo() == null
                    && (path == null || path.isEmpty() || "/".equals(path))
                    && origin.getRawQuery() == null
                    && origin.getRawFragment() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    @Bean
    @Order(1)
    SecurityFilterChain restrictiveSecurityFilterChain(HttpSecurity http,
                                                        CookieCsrfTokenRepository csrfRepository,
                                                        CorsConfigurationSource corsConfigurationSource,
                                                        SecurityContextRepository securityContextRepository,
                                                        SecurityProblemWriter problemWriter,
                                                        AuthRateLimitFilter rateLimitFilter) throws Exception {
        return SecurityHttpConfiguration.create(http, csrfRepository, corsConfigurationSource,
                securityContextRepository, problemWriter, rateLimitFilter, false);
    }
}
