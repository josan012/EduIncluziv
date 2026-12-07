package md.eduincluziv.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class RestrictiveSecurityConfigurationTest {
    @Test
    void productionRequiresSecureSessionCookie() {
        assertThrows(IllegalStateException.class,
                () -> new RestrictiveSecurityConfiguration(false, "https://frontend.example.test", false, "INFO", "INFO", "WARN", "WARN"));
    }

    @Test
    void productionRejectsDevelopmentAndWildcardCorsOrigins() {
        assertThrows(IllegalStateException.class,
                () -> new RestrictiveSecurityConfiguration(true, "http://localhost:5173", false, "INFO", "INFO", "WARN", "WARN"));
        assertThrows(IllegalStateException.class,
                () -> new RestrictiveSecurityConfiguration(true, "https://*.example.test", false, "INFO", "INFO", "WARN", "WARN"));
    }

    @Test
    void productionRejectsGlobalDebugLogging() {
        assertThrows(IllegalStateException.class,
                () -> new RestrictiveSecurityConfiguration(true, "https://frontend.example.test", true, "INFO", "INFO", "WARN", "WARN"));
        assertThrows(IllegalStateException.class,
                () -> new RestrictiveSecurityConfiguration(true, "https://frontend.example.test", false, "DEBUG", "INFO", "WARN", "WARN"));
        assertThrows(IllegalStateException.class,
                () -> new RestrictiveSecurityConfiguration(true, "https://frontend.example.test", false, "INFO", "TRACE", "WARN", "WARN"));
        assertThrows(IllegalStateException.class,
                () -> new RestrictiveSecurityConfiguration(true, "https://frontend.example.test", false, "INFO", "INFO", "WARN", "DEBUG"));
    }

    @Test
    void productionAcceptsExplicitHttpsOrigins() {
        assertDoesNotThrow(() -> new RestrictiveSecurityConfiguration(true,
                "https://frontend.example.test,https://admin.example.test", false, "INFO", "INFO", "WARN", "WARN"));
    }
}
