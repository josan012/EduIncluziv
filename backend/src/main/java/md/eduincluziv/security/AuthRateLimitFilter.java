package md.eduincluziv.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private final FixedWindowRateLimiter limiter;
    private final ObjectMapper objectMapper;
    private final boolean enabled;

    public AuthRateLimitFilter(FixedWindowRateLimiter limiter, ObjectMapper objectMapper,
                               @Value("${app.security.rate-limit.enabled:true}") boolean enabled) {
        this.limiter = limiter;
        this.objectMapper = objectMapper;
        this.enabled = enabled;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Policy policy = policy(request.getMethod(), request.getRequestURI());
        if (enabled && policy != null) {
            String key = request.getRemoteAddr() + ':' + request.getRequestURI();
            if (!limiter.allow(key, policy.limit(), policy.duration())) {
                ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                        "Too many requests. Try again later.");
                problem.setTitle(HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase());
                problem.setInstance(URI.create(request.getRequestURI()));
                problem.setProperty("code", "RATE_LIMITED");
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setHeader("Retry-After", Long.toString(policy.duration().toSeconds()));
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                objectMapper.writeValue(response.getOutputStream(), problem);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private Policy policy(String method, String path) {
        boolean dashboardRead = "GET".equals(method)
                && ("/api/v1/dashboard".equals(path) || "/api/v1/dashboard/".equals(path));
        if (!"POST".equals(method) && !"PUT".equals(method) && !"DELETE".equals(method) && !dashboardRead) {
            return null;
        }
        if ("DELETE".equals(method) && "/api/v1/auth/mfa".equals(path)) {
            return new Policy(10, Duration.ofMinutes(15));
        }
        if (dashboardRead) {
            return new Policy(120, Duration.ofMinutes(1));
        }
        if ("PUT".equals(method) && "/api/v1/auth/password".equals(path)) {
            return new Policy(10, Duration.ofMinutes(15));
        }
        return switch (path) {
            case "/api/v1/auth/registrations", "/api/v1/auth/password-recovery" -> new Policy(5, Duration.ofHours(1));
            case "/api/v1/auth/administrator-registrations" -> new Policy(20, Duration.ofHours(1));
            case "/api/v1/auth/sessions", "/api/v1/auth/sessions/mfa",
                 "/api/v1/auth/email-verification/resend", "/api/v1/auth/email-verification/complete",
                 "/api/v1/auth/password-recovery/complete",
                 "/api/v1/auth/mfa/enrollments/confirmation" -> new Policy(10, Duration.ofMinutes(15));
            default -> null;
        };
    }

    private record Policy(int limit, Duration duration) {
    }
}
