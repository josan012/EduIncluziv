package md.eduincluziv.assessment.controller;

import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;
import jakarta.validation.Valid;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.dto.AssessmentResponse;
import md.eduincluziv.assessment.dto.CreateAssessmentRequest;
import md.eduincluziv.assessment.dto.UpdateAssessmentRequest;
import md.eduincluziv.assessment.service.AssessmentService;
import md.eduincluziv.security.AuthenticatedUser;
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
@RequestMapping("/api/v1/assessments")
public class AssessmentController {

    private final AssessmentService assessments;

    public AssessmentController(AssessmentService assessments) {
        this.assessments = assessments;
    }

    @GetMapping
    public Page<AssessmentResponse> list(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) UUID studentId,
            @RequestParam(required = false) AssessmentType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return assessments.findHistory(actor, studentId, type, fromDate, toDate, includeArchived, page, size);
    }

    @PostMapping
    public ResponseEntity<AssessmentResponse> create(@AuthenticationPrincipal AuthenticatedUser actor,
                                                      @Valid @RequestBody CreateAssessmentRequest request) {
        AssessmentResponse created = assessments.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/assessments/" + created.id())).body(created);
    }

    @GetMapping("/{assessmentId}")
    public AssessmentResponse get(@AuthenticationPrincipal AuthenticatedUser actor,
                                  @PathVariable UUID assessmentId) {
        return assessments.get(actor, assessmentId);
    }

    @PutMapping("/{assessmentId}")
    public AssessmentResponse replace(@AuthenticationPrincipal AuthenticatedUser actor,
                                      @PathVariable UUID assessmentId,
                                      @Valid @RequestBody UpdateAssessmentRequest request) {
        return assessments.update(actor, assessmentId, request);
    }

    @PostMapping("/{assessmentId}/archive")
    public ResponseEntity<Void> archive(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID assessmentId) {
        assessments.archive(actor, assessmentId);
        return ResponseEntity.noContent().build();
    }
}
