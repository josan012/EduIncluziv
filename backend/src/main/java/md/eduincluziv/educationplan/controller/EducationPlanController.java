package md.eduincluziv.educationplan.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import md.eduincluziv.educationplan.domain.EducationPlanStatus;
import md.eduincluziv.educationplan.dto.CreateEducationPlanRequest;
import md.eduincluziv.educationplan.dto.CreateObjectiveRequest;
import md.eduincluziv.educationplan.dto.CreateProgressEntryRequest;
import md.eduincluziv.educationplan.dto.EducationPlanResponse;
import md.eduincluziv.educationplan.dto.ObjectiveComponentResponse;
import md.eduincluziv.educationplan.dto.PlanTransitionRequest;
import md.eduincluziv.educationplan.dto.ProgressEntryResponse;
import md.eduincluziv.educationplan.dto.UpdateEducationPlanRequest;
import md.eduincluziv.educationplan.dto.UpdateObjectiveRequest;
import md.eduincluziv.educationplan.service.EducationPlanService;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.data.domain.Page;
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
@RequestMapping("/api/v1/education-plans")
public class EducationPlanController {
    private final EducationPlanService educationPlans;

    public EducationPlanController(EducationPlanService educationPlans) {
        this.educationPlans = educationPlans;
    }

    @PostMapping
    public ResponseEntity<EducationPlanResponse> create(@AuthenticationPrincipal AuthenticatedUser actor,
                                                        @Valid @RequestBody CreateEducationPlanRequest request) {
        EducationPlanResponse created = educationPlans.create(actor, request);
        return ResponseEntity.created(URI.create("/api/v1/education-plans/" + created.id())).body(created);
    }

    @GetMapping
    public Page<EducationPlanResponse> list(@AuthenticationPrincipal AuthenticatedUser actor,
                                           @RequestParam(required = false) UUID studentId,
                                           @RequestParam(required = false) String academicYear,
                                           @RequestParam(required = false) EducationPlanStatus status,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "25") int size) {
        return educationPlans.list(actor, studentId, academicYear, status, page, size);
    }

    @GetMapping("/{planId}")
    public EducationPlanResponse get(@AuthenticationPrincipal AuthenticatedUser actor,
                                     @PathVariable UUID planId) {
        return educationPlans.get(actor, planId);
    }

    @PutMapping("/{planId}")
    public EducationPlanResponse update(@AuthenticationPrincipal AuthenticatedUser actor,
                                        @PathVariable UUID planId,
                                        @Valid @RequestBody UpdateEducationPlanRequest request) {
        return educationPlans.update(actor, planId, request);
    }

    @PostMapping("/{planId}/transitions")
    public EducationPlanResponse transition(@AuthenticationPrincipal AuthenticatedUser actor,
                                           @PathVariable UUID planId,
                                           @Valid @RequestBody PlanTransitionRequest request) {
        return educationPlans.transition(actor, planId, request);
    }

    @GetMapping("/{planId}/objectives")
    public List<ObjectiveComponentResponse> objectiveTree(@AuthenticationPrincipal AuthenticatedUser actor,
                                                          @PathVariable UUID planId) {
        return educationPlans.getObjectiveTree(actor, planId);
    }

    @PostMapping("/{planId}/objectives")
    public ResponseEntity<ObjectiveComponentResponse> createObjective(@AuthenticationPrincipal AuthenticatedUser actor,
                                                                      @PathVariable UUID planId,
                                                                      @Valid @RequestBody CreateObjectiveRequest request) {
        ObjectiveComponentResponse created = educationPlans.createObjective(actor, planId, request);
        return ResponseEntity.created(URI.create("/api/v1/objectives/" + created.id())).body(created);
    }

    @PutMapping("/objectives/{objectiveId}")
    public ObjectiveComponentResponse updateObjective(@AuthenticationPrincipal AuthenticatedUser actor,
                                                      @PathVariable UUID objectiveId,
                                                      @Valid @RequestBody UpdateObjectiveRequest request) {
        return educationPlans.updateObjective(actor, objectiveId, request);
    }

    @PostMapping("/objectives/{objectiveId}/progress")
    public ResponseEntity<ProgressEntryResponse> addProgress(@AuthenticationPrincipal AuthenticatedUser actor,
                                                             @PathVariable UUID objectiveId,
                                                             @Valid @RequestBody CreateProgressEntryRequest request) {
        ProgressEntryResponse created = educationPlans.addProgress(actor, objectiveId, request);
        return ResponseEntity.created(URI.create("/api/v1/objectives/" + objectiveId + "/progress/" + created.id()))
                .body(created);
    }

    @GetMapping("/objectives/{objectiveId}/progress")
    public Page<ProgressEntryResponse> progressHistory(@AuthenticationPrincipal AuthenticatedUser actor,
                                                      @PathVariable UUID objectiveId,
                                                      @RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "25") int size) {
        return educationPlans.progressHistory(actor, objectiveId, page, size);
    }
}
