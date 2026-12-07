package md.eduincluziv.security;

import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.CorsConfigurationSource;

final class SecurityHttpConfiguration {

    private SecurityHttpConfiguration() {
    }

    static SecurityFilterChain create(HttpSecurity http,
                                      CookieCsrfTokenRepository csrfRepository,
                                      CorsConfigurationSource corsConfigurationSource,
                                      SecurityContextRepository securityContextRepository,
                                      SecurityProblemWriter problemWriter,
                                      AuthRateLimitFilter rateLimitFilter,
                                      boolean development) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(csrf -> csrf.csrfTokenRepository(csrfRepository))
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository)
                        .requireExplicitSave(true))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(fixation -> fixation.changeSessionId()))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(problemWriter)
                        .accessDeniedHandler(problemWriter))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers(HttpMethod.GET, "/actuator/health").permitAll();
                    authorize.requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf").permitAll();
                    authorize.requestMatchers(HttpMethod.POST,
                            "/api/v1/auth/registrations",
                            "/api/v1/auth/sessions",
                            "/api/v1/auth/sessions/mfa",
                            "/api/v1/auth/email-verification/resend",
                            "/api/v1/auth/email-verification/complete",
                            "/api/v1/auth/password-recovery",
                            "/api/v1/auth/password-recovery/complete").permitAll();
                    authorize.requestMatchers(HttpMethod.POST, "/api/v1/auth/administrator-registrations").hasRole("ADMIN");
                    authorize.requestMatchers(HttpMethod.GET, "/api/v1/auth/sessions").authenticated();
                    authorize.requestMatchers(HttpMethod.PUT, "/api/v1/auth/password").authenticated();
                    authorize.requestMatchers(HttpMethod.DELETE,
                            "/api/v1/auth/sessions/current",
                            "/api/v1/auth/sessions/*").authenticated();
                    authorize.requestMatchers("/api/v1/auth/mfa", "/api/v1/auth/mfa/**").authenticated();
                    authorize.requestMatchers("/api/v1/users/me").authenticated();
                    authorize.requestMatchers(HttpMethod.GET, "/api/v1/dashboard")
                            .hasAnyRole("ADMIN", "PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER");
                    authorize.requestMatchers("/api/v1/notifications", "/api/v1/notifications/**").authenticated();
                    authorize.requestMatchers("/api/v1/audit-events", "/api/v1/audit-events/**").hasRole("ADMIN");
                    authorize.requestMatchers(HttpMethod.GET, "/api/v1/regulations", "/api/v1/regulations/**").authenticated();
                    authorize.requestMatchers("/api/v1/regulations", "/api/v1/regulations/**").hasRole("ADMIN");
                    authorize.requestMatchers("/api/v1/blog-posts", "/api/v1/blog-posts/**").authenticated();
                    authorize.requestMatchers("/api/v1/users/**").hasRole("ADMIN");
                    authorize.requestMatchers("/api/v1/students/*/assignments",
                            "/api/v1/students/*/assignments/**").hasRole("ADMIN");
                    authorize.requestMatchers("/api/v1/students", "/api/v1/students/**")
                            .hasAnyRole("PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER");
                    authorize.requestMatchers("/api/v1/appointments", "/api/v1/appointments/**")
                            .hasAnyRole("PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER");
                    authorize.requestMatchers("/api/v1/education-plans", "/api/v1/education-plans/**")
                            .hasAnyRole("PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER");
                    authorize.requestMatchers("/api/v1/reports", "/api/v1/reports/**")
                            .hasAnyRole("PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER");
                    authorize.requestMatchers(HttpMethod.POST, "/api/v1/documents/reconciliation").hasRole("ADMIN");
                    authorize.requestMatchers("/api/v1/documents", "/api/v1/documents/**")
                            .hasAnyRole("PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER");
                    authorize.requestMatchers("/api/v1/assessments", "/api/v1/assessments/**",
                                    "/api/v1/sessions", "/api/v1/sessions/**")
                            .hasAnyRole("PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER");
                    authorize.requestMatchers(HttpMethod.GET, "/api/v1/classes", "/api/v1/classes/**")
                            .hasAnyRole("ADMIN", "PSYCHOLOGIST", "PSYCHOPEDAGOGUE", "SUPPORT_TEACHER");
                    authorize.requestMatchers(HttpMethod.POST, "/api/v1/classes", "/api/v1/classes/*/archive")
                            .hasRole("ADMIN");
                    authorize.requestMatchers(HttpMethod.PATCH, "/api/v1/classes/*").hasRole("ADMIN");
                    if (development) {
                        authorize.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    }
                    authorize.anyRequest().denyAll();
                })
                .addFilterBefore(rateLimitFilter, AuthorizationFilter.class);
        return http.build();
    }
}
