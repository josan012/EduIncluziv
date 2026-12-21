package md.eduincluziv.auth.controller;

import jakarta.validation.Valid;
import md.eduincluziv.auth.dto.MfaCodeRequest;
import md.eduincluziv.auth.dto.MfaConfirmationResponse;
import md.eduincluziv.auth.dto.MfaDisableRequest;
import md.eduincluziv.auth.dto.MfaEnrollmentResponse;
import md.eduincluziv.auth.service.MfaService;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth/mfa")
public class MfaController {

    private final MfaService mfaService;

    public MfaController(MfaService mfaService) {
        this.mfaService = mfaService;
    }

    @PostMapping("/enrollments")
    public ResponseEntity<MfaEnrollmentResponse> beginEnrollment(@AuthenticationPrincipal AuthenticatedUser actor) {
        MfaEnrollmentResponse response = mfaService.beginEnrollment(actor.id());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    @PostMapping("/enrollments/confirmation")
    public ResponseEntity<MfaConfirmationResponse> confirmEnrollment(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody MfaCodeRequest request) {
        MfaConfirmationResponse response = mfaService.confirmEnrollment(actor.id(), request.code());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@AuthenticationPrincipal AuthenticatedUser actor,
                        @Valid @RequestBody MfaDisableRequest request) {
        mfaService.disable(actor.id(), request.currentPassword(), request.code());
    }
}
