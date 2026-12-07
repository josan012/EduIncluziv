package md.eduincluziv.security;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Prevents permissive profile combinations from weakening a production launch. */
@Component
public final class SecurityProfileGuard {
    public SecurityProfileGuard(Environment environment) {
        Set<String> profiles = Arrays.stream(environment.getActiveProfiles()).collect(Collectors.toSet());
        if (profiles.contains("prod") && (profiles.contains("dev") || profiles.contains("test"))) {
            throw new IllegalStateException("The prod profile cannot be combined with dev or test.");
        }
    }
}
