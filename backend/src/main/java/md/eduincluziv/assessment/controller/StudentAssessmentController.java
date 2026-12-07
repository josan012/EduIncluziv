package md.eduincluziv.assessment.controller;

import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.dto.AssessmentResponse;
import md.eduincluziv.assessment.service.AssessmentService;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/students/{studentId}/assessments")
public class StudentAssessmentController {

    private final AssessmentService assessments;

    public StudentAssessmentController(AssessmentService assessments) {
        this.assessments = assessments;
    }

    @GetMapping
    public Page<AssessmentResponse> list(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID studentId,
            @RequestParam(required = false) AssessmentType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return assessments.findHistory(actor, studentId, type, fromDate, toDate, includeArchived, page, size);
    }
}
