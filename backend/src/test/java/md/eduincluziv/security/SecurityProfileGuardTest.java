package md.eduincluziv.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class SecurityProfileGuardTest {
    @Test
    void rejectsProductionCombinedWithDevelopmentOrTestProfiles() {
        MockEnvironment development = new MockEnvironment();
        development.setActiveProfiles("prod", "dev");
        MockEnvironment testing = new MockEnvironment();
        testing.setActiveProfiles("prod", "test");

        assertThrows(IllegalStateException.class, () -> new SecurityProfileGuard(development));
        assertThrows(IllegalStateException.class, () -> new SecurityProfileGuard(testing));
    }

    @Test
    void acceptsProductionByItselfAndNonProductionProfiles() {
        MockEnvironment production = new MockEnvironment();
        production.setActiveProfiles("prod");
        MockEnvironment development = new MockEnvironment();
        development.setActiveProfiles("dev");
        assertDoesNotThrow(() -> new SecurityProfileGuard(production));
        assertDoesNotThrow(() -> new SecurityProfileGuard(development));
    }
}
