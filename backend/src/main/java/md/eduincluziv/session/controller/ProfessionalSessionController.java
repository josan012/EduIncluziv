package md.eduincluziv.session.controller;

import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;
import jakarta.validation.Valid;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.session.domain.ActivityType;
import md.eduincluziv.session.dto.ProfessionalSessionRequest;
import md.eduincluziv.session.dto.ProfessionalSessionResponse;
import md.eduincluziv.session.dto.SessionStatisticsResponse;
import md.eduincluziv.session.dto.UpdateProfessionalSessionRequest;
import md.eduincluziv.session.service.ProfessionalSessionService;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sessions")
public class ProfessionalSessionController {

    private final ProfessionalSessionService sessions;

    public ProfessionalSessionController(ProfessionalSessionService sessions) {
        this.sessions = sessions;
    }

    @GetMapping
    public Page<ProfessionalSessionResponse> list(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) ActivityType activityType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return sessions.findOwned(actor, fromDate, toDate, activityType, page, size);
    }

    @GetMapping("/statistics")
    public SessionStatisticsResponse statistics(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) ActivityType activityType) {
        return sessions.statistics(actor, fromDate, toDate, activityType);
    }

    @PostMapping
    public ResponseEntity<ProfessionalSessionResponse> create(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody ProfessionalSessionRequest request) {
        ProfessionalSessionResponse created = sessions.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/sessions/" + created.id())).body(created);
    }

    @GetMapping("/{sessionId}")
    public ProfessionalSessionResponse get(@AuthenticationPrincipal AuthenticatedUser actor,
                                           @PathVariable UUID sessionId) {
        return sessions.get(actor, sessionId);
    }

    @PutMapping("/{sessionId}")
    public ProfessionalSessionResponse replace(@AuthenticationPrincipal AuthenticatedUser actor,
                                                @PathVariable UUID sessionId,
                                                @Valid @RequestBody UpdateProfessionalSessionRequest request) {
        return sessions.update(actor, sessionId, request);
    }

    @PostMapping("/{sessionId}/archive")
    public ResponseEntity<Void> archive(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID sessionId) {
        sessions.archive(actor, sessionId);
        return ResponseEntity.noContent().build();
    }
}
