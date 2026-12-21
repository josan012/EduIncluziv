package md.eduincluziv.educationplan.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.educationplan.domain.EducationPlanState;
import md.eduincluziv.educationplan.domain.EducationPlanLifecycle;
import md.eduincluziv.educationplan.domain.EducationPlanStateResolver;
import md.eduincluziv.educationplan.domain.EducationPlanStatus;
import md.eduincluziv.educationplan.domain.ObjectiveKind;
import md.eduincluziv.educationplan.domain.PlanComponent;
import md.eduincluziv.educationplan.domain.PlanTransitionAction;
import md.eduincluziv.educationplan.dto.CreateEducationPlanRequest;
import md.eduincluziv.educationplan.dto.CreateObjectiveRequest;
import md.eduincluziv.educationplan.dto.CreateProgressEntryRequest;
import md.eduincluziv.educationplan.dto.EducationPlanResponse;
import md.eduincluziv.educationplan.dto.ObjectiveComponentResponse;
import md.eduincluziv.educationplan.dto.PlanTransitionRequest;
import md.eduincluziv.educationplan.dto.ProgressEntryResponse;
import md.eduincluziv.educationplan.dto.UpdateEducationPlanRequest;
import md.eduincluziv.educationplan.dto.UpdateObjectiveRequest;
import md.eduincluziv.educationplan.entity.EducationPlan;
import md.eduincluziv.educationplan.entity.ObjectiveRecord;
import md.eduincluziv.educationplan.entity.ProgressEntry;
import md.eduincluziv.educationplan.mapper.EducationPlanMapper;
import md.eduincluziv.educationplan.mapper.ObjectiveMapper;
import md.eduincluziv.educationplan.mapper.ProgressEntryMapper;
import md.eduincluziv.educationplan.repository.EducationPlanRepository;
import md.eduincluziv.educationplan.repository.ObjectiveRepository;
import md.eduincluziv.educationplan.repository.ProgressEntryRepository;
import md.eduincluziv.educationplan.validator.EducationPlanValidator;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.student.api.StudentAccessQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EducationPlanService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_COMPONENTS_PER_PLAN = 500;
    private static final int MAX_OBJECTIVE_DEPTH = 8;

    private final EducationPlanRepository plans;
    private final ObjectiveRepository objectives;
    private final ProgressEntryRepository progressEntries;
    private final StudentAccessQuery students;
    private final EducationPlanStateResolver stateResolver;
    private final EducationPlanValidator validator;
    private final EducationPlanMapper planMapper;
    private final ObjectiveMapper objectiveMapper;
    private final ProgressEntryMapper progressMapper;
    private final AuditRecorder audit;
    private final Clock clock;

    public EducationPlanService(EducationPlanRepository plans, ObjectiveRepository objectives,
                                ProgressEntryRepository progressEntries, StudentAccessQuery students,
                                EducationPlanStateResolver stateResolver,
                                EducationPlanValidator validator, EducationPlanMapper planMapper,
                                ObjectiveMapper objectiveMapper, ProgressEntryMapper progressMapper,
                                AuditRecorder audit, Clock clock) {
        this.plans = plans;
        this.objectives = objectives;
        this.progressEntries = progressEntries;
        this.students = students;
        this.stateResolver = stateResolver;
        this.validator = validator;
        this.planMapper = planMapper;
        this.objectiveMapper = objectiveMapper;
        this.progressMapper = progressMapper;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public EducationPlanResponse create(ActorIdentity actor, CreateEducationPlanRequest request) {
        students.findActiveAssignedStudentForMutation(actor, request.studentId()).orElseThrow(this::notFound);
        validator.validate(request.academicYear(), request.startDate(), request.endDate());
        var now = clock.instant();
        EducationPlan plan = plans.saveAndFlush(new EducationPlan(request.studentId(), actor.id(), request.planType(),
                request.title(), request.description(), request.academicYear(), request.startDate(),
                request.endDate(), now));
        audit.record(actor.id(), "EDUCATION_PLAN_CREATED", "EDUCATION_PLAN", plan.getId(), "SUCCEEDED");
        return planMapper.toResponse(plan);
    }

    @Transactional(readOnly = true)
    public EducationPlanResponse get(ActorIdentity actor, UUID planId) {
        students.requireProfessional(actor);
        EducationPlan plan = plans.findById(planId).orElseThrow(this::notFound);
        students.requireAssignedStudent(actor, plan.getStudentId());
        return planMapper.toResponse(plan);
    }

    @Transactional(readOnly = true)
    public Page<EducationPlanResponse> list(ActorIdentity actor, UUID studentId, String academicYear,
                                           EducationPlanStatus status, int page, int size) {
        students.requireProfessional(actor);
        validatePage(page, size);
        if (studentId != null) {
            students.requireAssignedStudent(actor, studentId);
        }
        if (academicYear != null) {
            validator.validateAcademicYear(academicYear);
        }
        return findAuthorizedPlans(actor, studentId, academicYear, status, page, size).map(planMapper::toResponse);
    }

    @Transactional
    public EducationPlanResponse update(ActorIdentity actor, UUID planId, UpdateEducationPlanRequest request) {
        EducationPlan plan = loadOwnerPlanForUpdate(actor, planId);
        requireVersion(request.version(), plan.getVersion());
        if (!new EducationPlanLifecycle(plan.getStatus(), stateResolver).allowsDraftEdits()) {
            throw planConflict("Only draft education plans can be edited.");
        }
        validator.validate(request.academicYear(), request.startDate(), request.endDate());
        if (objectives.existsDueDateOutsidePlan(planId, request.startDate(), request.endDate())) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAN_DATES_CONFLICT_WITH_OBJECTIVES",
                    "Plan dates cannot exclude an existing objective due date.");
        }
        plan.updateDetails(request.planType(), request.title(), request.description(), request.academicYear(),
                request.startDate(), request.endDate(), clock.instant());
        plans.flush();
        audit.record(actor.id(), "EDUCATION_PLAN_UPDATED", "EDUCATION_PLAN", planId, "SUCCEEDED");
        return planMapper.toResponse(plan);
    }

    @Transactional
    public EducationPlanResponse transition(ActorIdentity actor, UUID planId, PlanTransitionRequest request) {
        EducationPlan plan = loadOwnerPlanForUpdate(actor, planId);
        requireVersion(request.version(), plan.getVersion());
        if (request.action() == PlanTransitionAction.APPROVE
                || request.action() == PlanTransitionAction.RETURN_FOR_REVISION) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PLAN_APPROVAL_POLICY_UNCONFIGURED",
                    "Plan approval is disabled until an institutional approver policy is configured.");
        }
        EducationPlanLifecycle lifecycle = new EducationPlanLifecycle(plan.getStatus(), stateResolver);
        EducationPlanStatus next;
        try {
            next = lifecycle.apply(request.action());
        } catch (IllegalStateException exception) {
            throw planConflict("The requested lifecycle transition is not valid in the current plan state.");
        }
        plan.transitionTo(next, clock.instant());
        plans.flush();
        audit.record(actor.id(), "EDUCATION_PLAN_" + request.action().name(), "EDUCATION_PLAN", planId, "SUCCEEDED");
        return planMapper.toResponse(plan);
    }

    @Transactional(readOnly = true)
    public List<ObjectiveComponentResponse> getObjectiveTree(ActorIdentity actor, UUID planId) {
        EducationPlan plan = loadReadablePlan(actor, planId);
        List<ObjectiveRecord> records = objectives.findTop501ByEducationPlanIdOrderByDisplayOrderAscIdAsc(plan.getId());
        List<PlanComponent> tree = objectiveMapper.toCompositeTree(records);
        return tree.stream().map(objectiveMapper::toResponse).toList();
    }

    @Transactional
    public ObjectiveComponentResponse createObjective(ActorIdentity actor, UUID planId,
                                                     CreateObjectiveRequest request) {
        EducationPlan plan = loadOwnerPlanForUpdate(actor, planId);
        if (!new EducationPlanLifecycle(plan.getStatus(), stateResolver).allowsDraftEdits()) {
            throw planConflict("Objectives can only be added to a draft plan.");
        }
        List<ObjectiveRecord> current = objectives.findTop501ByEducationPlanIdOrderByDisplayOrderAscIdAsc(planId);
        if (current.size() >= MAX_COMPONENTS_PER_PLAN) {
            throw new ApiException(HttpStatus.CONFLICT, "OBJECTIVE_LIMIT_REACHED",
                    "The plan has reached the maximum of 500 objective components.");
        }
        validateObjectiveDate(plan, request.dueDate());
        validateParentAndDepth(current, request.parentObjectiveId(), planId);
        ObjectiveRecord saved = objectives.saveAndFlush(new ObjectiveRecord(planId, request.parentObjectiveId(),
                request.kind(), request.title(), request.description(), request.displayOrder(), request.dueDate(),
                clock.instant()));
        audit.record(actor.id(), "OBJECTIVE_CREATED", "EDUCATION_PLAN", planId, "SUCCEEDED");
        return objectiveMapper.toResponse(componentFor(saved));
    }

    @Transactional
    public ObjectiveComponentResponse updateObjective(ActorIdentity actor, UUID objectiveId,
                                                      UpdateObjectiveRequest request) {
        students.requireProfessional(actor);
        ObjectiveRecord reference = objectives.findById(objectiveId).orElseThrow(this::notFound);
        EducationPlan plan = loadOwnerPlanForUpdate(actor, reference.getEducationPlanId());
        if (!new EducationPlanLifecycle(plan.getStatus(), stateResolver).allowsDraftEdits()) {
            throw planConflict("Objectives can only be modified while their plan is a draft.");
        }
        ObjectiveRecord objective = objectives.findForUpdate(objectiveId, plan.getId()).orElseThrow(this::notFound);
        requireVersion(request.version(), objective.getVersion());
        validateObjectiveDate(plan, request.dueDate());
        objective.update(request.title(), request.description(), request.displayOrder(), request.dueDate(), clock.instant());
        objectives.flush();
        audit.record(actor.id(), "OBJECTIVE_UPDATED", "EDUCATION_PLAN", plan.getId(), "SUCCEEDED");
        return objectiveMapper.toResponse(componentFor(objective));
    }

    @Transactional
    public ProgressEntryResponse addProgress(ActorIdentity actor, UUID objectiveId,
                                             CreateProgressEntryRequest request) {
        students.requireProfessional(actor);
        ObjectiveRecord reference = objectives.findById(objectiveId).orElseThrow(this::notFound);
        EducationPlan plan = loadOwnerPlanForUpdate(actor, reference.getEducationPlanId());
        if (!new EducationPlanLifecycle(plan.getStatus(), stateResolver).allowsProgress()) {
            throw planConflict("Progress can only be recorded on an active education plan.");
        }
        ObjectiveRecord objective = objectives.findByIdAndEducationPlanId(objectiveId, plan.getId())
                .orElseThrow(this::notFound);
        if (request.observedOn().isBefore(plan.getStartDate()) || request.observedOn().isAfter(plan.getEndDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PROGRESS_DATE_OUTSIDE_PLAN",
                    "The observation date must fall within the plan dates.");
        }
        ProgressEntry entry = progressEntries.saveAndFlush(new ProgressEntry(plan.getId(), objective.getId(),
                actor.id(), request.observedOn(), request.observation(), request.evidenceDescription(), clock.instant()));
        audit.record(actor.id(), "PLAN_PROGRESS_RECORDED", "EDUCATION_PLAN", plan.getId(), "SUCCEEDED");
        return progressMapper.toResponse(entry);
    }

    @Transactional(readOnly = true)
    public Page<ProgressEntryResponse> progressHistory(ActorIdentity actor, UUID objectiveId,
                                                       int page, int size) {
        students.requireProfessional(actor);
        validatePage(page, size);
        ObjectiveRecord objective = objectives.findById(objectiveId).orElseThrow(this::notFound);
        EducationPlan plan = loadReadablePlan(actor, objective.getEducationPlanId());
        return progressEntries.findAllByEducationPlanIdAndObjectiveId(plan.getId(), objectiveId,
                        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "observedOn")
                                .and(Sort.by(Sort.Direction.DESC, "recordedAt"))))
                .map(progressMapper::toResponse);
    }

    private EducationPlan loadReadablePlan(ActorIdentity actor, UUID planId) {
        students.requireProfessional(actor);
        EducationPlan plan = plans.findById(planId).orElseThrow(this::notFound);
        students.requireAssignedStudent(actor, plan.getStudentId());
        return plan;
    }

    private EducationPlan loadOwnerPlanForUpdate(ActorIdentity actor, UUID planId) {
        students.requireProfessional(actor);
        UUID studentId = plans.findStudentIdByIdAndResponsibleSpecialistId(planId, actor.id())
                .orElseThrow(this::notFound);
        students.requireAssignedStudentForMutation(actor, studentId);
        return plans.findForUpdateByIdAndResponsibleSpecialistId(planId, actor.id()).orElseThrow(this::notFound);
    }

    private Page<EducationPlan> findAuthorizedPlans(ActorIdentity actor, UUID studentId, String academicYear,
                                                     EducationPlanStatus status, int page, int size) {
        Sort sort = Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by(Sort.Direction.ASC, "id"));
        long selectedFrom = (long) page * size;
        long selectedTo = selectedFrom + size;
        long authorizedCount = 0;
        List<EducationPlan> selected = new ArrayList<>(size);
        int candidatePage = 0;
        Page<EducationPlan> candidates;
        do {
            candidates = plans.findCandidates(studentId, academicYear, status,
                    PageRequest.of(candidatePage, 100, sort));
            List<UUID> candidateStudentIds = candidates.getContent().stream()
                    .map(EducationPlan::getStudentId).distinct().toList();
            Set<UUID> assigned = candidateStudentIds.isEmpty()
                    ? Set.of() : students.findAssignedStudentIds(actor, candidateStudentIds);
            for (EducationPlan candidate : candidates.getContent()) {
                if (assigned.contains(candidate.getStudentId())) {
                    if (authorizedCount >= selectedFrom && authorizedCount < selectedTo) {
                        selected.add(candidate);
                    }
                    authorizedCount++;
                }
            }
            candidatePage++;
        } while (candidates.hasNext());
        return new PageImpl<>(selected, PageRequest.of(page, size, sort), authorizedCount);
    }

    private void validateParentAndDepth(List<ObjectiveRecord> records, UUID parentId, UUID planId) {
        if (parentId == null) {
            return;
        }
        Map<UUID, ObjectiveRecord> byId = new HashMap<>();
        records.forEach(record -> byId.put(record.getId(), record));
        ObjectiveRecord parent = byId.get(parentId);
        if (parent == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_OBJECTIVE_PARENT",
                    "The parent must be a group within the same education plan.");
        }
        if (parent.getComponentType() != ObjectiveKind.GROUP) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_OBJECTIVE_PARENT",
                    "Individual objectives cannot contain child components.");
        }
        int depth = 1;
        UUID ancestorId = parentId;
        while (ancestorId != null) {
            if (depth > MAX_OBJECTIVE_DEPTH) {
                throw new ApiException(HttpStatus.CONFLICT, "OBJECTIVE_DEPTH_LIMIT",
                        "Objective nesting cannot exceed eight levels.");
            }
            ObjectiveRecord ancestor = byId.get(ancestorId);
            if (ancestor == null || !ancestor.getEducationPlanId().equals(planId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_OBJECTIVE_PARENT",
                        "The parent must belong to the same education plan.");
            }
            ancestorId = ancestor.getParentObjectiveId();
            depth++;
        }
        if (depth > MAX_OBJECTIVE_DEPTH) {
            throw new ApiException(HttpStatus.CONFLICT, "OBJECTIVE_DEPTH_LIMIT",
                    "Objective nesting cannot exceed eight levels.");
        }
    }

    private void validateObjectiveDate(EducationPlan plan, LocalDate dueDate) {
        if (dueDate != null && (dueDate.isBefore(plan.getStartDate()) || dueDate.isAfter(plan.getEndDate()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OBJECTIVE_DATE_OUTSIDE_PLAN",
                    "An objective due date must fall within the plan dates.");
        }
    }

    private PlanComponent componentFor(ObjectiveRecord record) {
        if (record.getComponentType() == ObjectiveKind.GROUP) {
            return new md.eduincluziv.educationplan.domain.ObjectiveGroup(record.getId(), record.getTitle(),
                    record.getDescription(), record.getDisplayOrder(), record.getDueDate(), record.getVersion(), List.of());
        }
        return new md.eduincluziv.educationplan.domain.IndividualObjective(record.getId(), record.getTitle(),
                record.getDescription(), record.getDisplayOrder(), record.getDueDate(), record.getVersion());
    }

    private void requireVersion(Long expected, long actual) {
        if (expected == null || expected != actual) {
            throw new ApiException(HttpStatus.CONFLICT, "CONCURRENT_UPDATE",
                    "The resource changed after it was loaded. Reload and retry.");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        }
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "EDUCATION_PLAN_NOT_FOUND",
                "The requested education plan or resource was not found.");
    }

    private ApiException planConflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_PLAN_OPERATION", message);
    }

}
