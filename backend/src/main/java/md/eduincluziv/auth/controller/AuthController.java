package md.eduincluziv.auth.controller;

import java.util.List;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import md.eduincluziv.auth.dto.CompletePasswordRecoveryRequest;
import md.eduincluziv.auth.dto.ChangePasswordRequest;
import md.eduincluziv.auth.dto.LoginRequest;
import md.eduincluziv.auth.dto.LoginResponse;
import md.eduincluziv.auth.dto.MessageResponse;
import md.eduincluziv.auth.dto.PasswordRecoveryRequest;
import md.eduincluziv.auth.dto.RegistrationRequest;
import md.eduincluziv.auth.dto.TokenRequest;
import md.eduincluziv.user.dto.CreateUserRequest;
import md.eduincluziv.auth.service.AuthService;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.security.SessionRevocationService;
import md.eduincluziv.security.SessionSummary;
import md.eduincluziv.user.dto.UserResponse;
import md.eduincluziv.user.service.UserAdministrationService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final UserAdministrationService users;
    private final SessionRevocationService sessions;

    public AuthController(AuthService authService,
                          UserAdministrationService users,
                          SessionRevocationService sessions) {
        this.authService = authService;
        this.users = users;
        this.sessions = sessions;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken csrfToken) {
        return new CsrfResponse(csrfToken.getToken());
    }

    @PostMapping("/registrations")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse register(@Valid @RequestBody RegistrationRequest request) {
        return authService.register(request);
    }

    @PostMapping("/administrator-registrations")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse registerByAdministrator(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody CreateUserRequest request) {
        return authService.createByAdministrator(actor.id(), request);
    }

    @PostMapping("/email-verification/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse resendVerification(@Valid @RequestBody PasswordRecoveryRequest request) {
        return authService.resendVerification(request.email());
    }

    @PostMapping("/email-verification/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyEmail(@Valid @RequestBody TokenRequest request) {
        authService.verifyEmail(request.token());
    }

    @PostMapping("/password-recovery")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse requestRecovery(@Valid @RequestBody PasswordRecoveryRequest request) {
        return authService.requestPasswordRecovery(request.email());
    }

    @PostMapping("/password-recovery/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void completeRecovery(@Valid @RequestBody CompletePasswordRecoveryRequest request) {
        authService.completePasswordRecovery(request.token(), request.newPassword());
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AuthenticatedUser actor,
                               @Valid @RequestBody ChangePasswordRequest request,
                               HttpServletRequest servletRequest) {
        String currentSessionId = servletRequest.getSession(false) == null
                ? null : servletRequest.getSession(false).getId();
        authService.changePassword(actor.id(), request, currentSessionId);
    }

    @PostMapping("/sessions")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                               HttpServletRequest servletRequest,
                                               HttpServletResponse servletResponse) {
        LoginResponse result = authService.login(request.email(), request.password(), request.mfaCode(),
                servletRequest, servletResponse);
        return ResponseEntity.status(result.mfaRequired() ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .cacheControl(CacheControl.noStore()).body(result);
    }

    @PostMapping("/sessions/mfa")
    public ResponseEntity<LoginResponse> completeMfaLogin(@Valid @RequestBody md.eduincluziv.auth.dto.MfaCodeRequest request,
                                                          HttpServletRequest servletRequest,
                                                          HttpServletResponse servletResponse) {
        LoginResponse result = authService.completeMfaLogin(request.code(), servletRequest, servletResponse);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    @DeleteMapping("/sessions/current")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(request, response);
    }

    @GetMapping("/sessions")
    public List<SessionSummary> sessions(@AuthenticationPrincipal AuthenticatedUser actor,
                                         HttpServletRequest request) {
        String currentSessionId = request.getSession(false) == null ? null : request.getSession(false).getId();
        return sessions.list(actor.email(), currentSessionId);
    }

    @DeleteMapping("/sessions/{sessionReference}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeSession(@AuthenticationPrincipal AuthenticatedUser actor,
                              @PathVariable String sessionReference,
                              HttpServletRequest request,
                              HttpServletResponse response) {
        String currentSessionId = request.getSession(false) == null ? null : request.getSession(false).getId();
        boolean current = sessions.revoke(actor.email(), sessionReference, currentSessionId);
        if (current) {
            authService.logout(request, response);
        }
    }

    public record CsrfResponse(String token) {
    }
}
