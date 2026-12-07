package md.eduincluziv.educationplan.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.config.TimeConfiguration;
import md.eduincluziv.educationplan.domain.ActivePlanState;
import md.eduincluziv.educationplan.domain.ArchivedPlanState;
import md.eduincluziv.educationplan.domain.CompletedPlanState;
import md.eduincluziv.educationplan.domain.DraftPlanState;
import md.eduincluziv.educationplan.domain.EducationPlanStatus;
import md.eduincluziv.educationplan.domain.EducationPlanType;
import md.eduincluziv.educationplan.domain.ObjectiveKind;
import md.eduincluziv.educationplan.domain.PendingApprovalPlanState;
import md.eduincluziv.educationplan.domain.EducationPlanStateResolver;
import md.eduincluziv.educationplan.domain.PlanTransitionAction;
import md.eduincluziv.educationplan.dto.CreateEducationPlanRequest;
import md.eduincluziv.educationplan.dto.CreateObjectiveRequest;
import md.eduincluziv.educationplan.dto.CreateProgressEntryRequest;
import md.eduincluziv.educationplan.dto.PlanTransitionRequest;
import md.eduincluziv.educationplan.dto.UpdateEducationPlanRequest;
import md.eduincluziv.educationplan.entity.EducationPlan;
import md.eduincluziv.educationplan.mapper.EducationPlanMapper;
import md.eduincluziv.educationplan.mapper.ObjectiveMapper;
import md.eduincluziv.educationplan.mapper.ProgressEntryMapper;
import md.eduincluziv.educationplan.service.EducationPlanService;
import md.eduincluziv.educationplan.validator.EducationPlanValidator;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.entity.StudentSpecialistAssignment;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.user.service.UserAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({EducationPlanService.class, EducationPlanValidator.class, EducationPlanStateResolver.class,
        DraftPlanState.class, PendingApprovalPlanState.class, ActivePlanState.class,
        CompletedPlanState.class, ArchivedPlanState.class, EducationPlanMapper.class, ObjectiveMapper.class,
        ProgressEntryMapper.class, StudentAccessPolicy.class, UserAccessService.class, AuditService.class,
        TimeConfiguration.class})
@Testcontainers(disabledWithoutDocker = true)
class EducationPlanIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.flyway.enabled", () -> true);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private EducationPlanService service;
    @Autowired private EducationPlanRepository plans;
    @Autowired private ObjectiveRepository objectives;
    @Autowired private ProgressEntryRepository progress;
    @Autowired private StudentRepository students;
    @Autowired private StudentSpecialistAssignmentRepository assignments;
    @Autowired private UserAccountRepository users;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void createsBothPlanTypesAndScopesListAndDetailToAssignedProfessionals() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount owner = activeSpecialist("plan-owner@example.org", now);
        UserAccount outsider = activeSpecialist("plan-outsider@example.org", now);
        users.saveAllAndFlush(List.of(owner, outsider));
        Student student = assignedStudent(owner, "PLAN-SCOPE-1", now);
        AuthenticatedUser ownerActor = actor(owner);
        AuthenticatedUser outsiderActor = actor(outsider);

        var individual = service.create(ownerActor, request(student.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));
        var annual = service.create(ownerActor, request(student.getId(), EducationPlanType.ANNUAL_PROFESSIONAL));

        assertThat(service.list(ownerActor, student.getId(), "2026-2027", null, 0, 20).getTotalElements()).isEqualTo(2);
        assertThat(service.get(ownerActor, individual.id()).status()).isEqualTo(EducationPlanStatus.DRAFT);
        assertThat(service.get(ownerActor, annual.id()).planType()).isEqualTo(EducationPlanType.ANNUAL_PROFESSIONAL);
        assertThat(service.list(outsiderActor, null, null, null, 0, 20).getTotalElements()).isZero();
        assertThatThrownBy(() -> service.get(outsiderActor, individual.id()))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assignments.findHistoryByStudentId(student.getId()).stream()
                .filter(assignment -> assignment.getRevokedAt() == null).findFirst().orElseThrow()
                .revoke(owner.getId(), now.plusSeconds(60));
        assignments.flush();
        assertThat(service.list(ownerActor, null, null, null, 0, 20).getTotalElements()).isZero();
    }

    @Test
    void submitsDraftButDeniesApprovalUntilInstitutionalPolicyExists() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount owner = activeSpecialist("plan-approval@example.org", now);
        users.saveAndFlush(owner);
        Student student = assignedStudent(owner, "PLAN-APPROVAL-1", now);
        AuthenticatedUser actor = actor(owner);
        var created = service.create(actor, request(student.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));

        var pending = service.transition(actor, created.id(), new PlanTransitionRequest(
                PlanTransitionAction.SUBMIT_FOR_APPROVAL, created.version()));
        assertThat(pending.status()).isEqualTo(EducationPlanStatus.PENDING_APPROVAL);
        assertThatThrownBy(() -> service.transition(actor, created.id(), new PlanTransitionRequest(
                PlanTransitionAction.APPROVE, pending.version())))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode()).isEqualTo("PLAN_APPROVAL_POLICY_UNCONFIGURED");
        assertThat(service.get(actor, created.id()).status()).isEqualTo(EducationPlanStatus.PENDING_APPROVAL);
        assertThatThrownBy(() -> service.update(actor, created.id(), update(pending.version())))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getStatus()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void buildsNestedCompositeRejectsCrossPlanAndLeafParentsAndEnforcesHierarchyLimits() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount owner = activeSpecialist("plan-tree@example.org", now);
        users.saveAndFlush(owner);
        Student firstStudent = assignedStudent(owner, "PLAN-TREE-1", now);
        Student secondStudent = assignedStudent(owner, "PLAN-TREE-2", now);
        AuthenticatedUser actor = actor(owner);
        var firstPlan = service.create(actor, request(firstStudent.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));
        var secondPlan = service.create(actor, request(secondStudent.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));
        var root = service.createObjective(actor, firstPlan.id(), objective(null, ObjectiveKind.GROUP, "Root", 0));
        var nested = service.createObjective(actor, firstPlan.id(), objective(root.id(), ObjectiveKind.GROUP, "Nested", 1));
        var leaf = service.createObjective(actor, firstPlan.id(), objective(nested.id(), ObjectiveKind.INDIVIDUAL, "Leaf", 2));
        var foreignParent = service.createObjective(actor, secondPlan.id(), objective(null, ObjectiveKind.GROUP,
                "Other plan", 0));

        var tree = service.getObjectiveTree(actor, firstPlan.id());
        assertThat(tree).hasSize(1);
        assertThat(tree.getFirst().children().getFirst().children().getFirst().id()).isEqualTo(leaf.id());
        assertThatThrownBy(() -> service.createObjective(actor, firstPlan.id(),
                objective(foreignParent.id(), ObjectiveKind.INDIVIDUAL, "Invalid cross-plan", 3)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.createObjective(actor, firstPlan.id(),
                objective(leaf.id(), ObjectiveKind.GROUP, "Cannot parent a leaf", 3)))
                .isInstanceOf(ApiException.class);

        UUID parentId = root.id();
        for (int level = 2; level <= 8; level++) {
            parentId = service.createObjective(actor, firstPlan.id(),
                    objective(parentId, ObjectiveKind.GROUP, "Depth " + level, level)).id();
        }
        UUID tooDeepParent = parentId;
        assertThatThrownBy(() -> service.createObjective(actor, firstPlan.id(),
                objective(tooDeepParent, ObjectiveKind.INDIVIDUAL, "Too deep", 10)))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode()).isEqualTo("OBJECTIVE_DEPTH_LIMIT");
    }

    @Test
    void draftPlanDatesCannotExcludeExistingObjectiveDueDates() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount owner = activeSpecialist("plan-dates@example.org", now);
        users.saveAndFlush(owner);
        Student student = assignedStudent(owner, "PLAN-DATES-1", now);
        AuthenticatedUser actor = actor(owner);
        var plan = service.create(actor, request(student.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));
        service.createObjective(actor, plan.id(), objective(null, ObjectiveKind.INDIVIDUAL, "Objective", 0));

        UpdateEducationPlanRequest narrowedDates = new UpdateEducationPlanRequest(
                EducationPlanType.INDIVIDUAL_EDUCATIONAL, "Updated", "Description", "2026-2027",
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 9, 30), plan.version());
        assertThatThrownBy(() -> service.update(actor, plan.id(), narrowedDates))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode())
                .isEqualTo("PLAN_DATES_CONFLICT_WITH_OBJECTIVES");
    }

    @Test
    void databaseRejectsSelfParenting() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount owner = activeSpecialist("plan-cycle@example.org", now);
        users.saveAndFlush(owner);
        Student student = assignedStudent(owner, "PLAN-CYCLE-1", now);
        AuthenticatedUser actor = actor(owner);
        var plan = service.create(actor, request(student.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));
        var first = service.createObjective(actor, plan.id(), objective(null, ObjectiveKind.GROUP, "First", 0));
        assertThatThrownBy(() -> jdbc.update("UPDATE objectives SET parent_objective_id = ? WHERE id = ?",
                first.id(), first.id())).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsIndirectObjectiveCycles() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount owner = activeSpecialist("plan-cycle-indirect@example.org", now);
        users.saveAndFlush(owner);
        Student student = assignedStudent(owner, "PLAN-CYCLE-2", now);
        AuthenticatedUser actor = actor(owner);
        var plan = service.create(actor, request(student.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));
        var first = service.createObjective(actor, plan.id(), objective(null, ObjectiveKind.GROUP, "First", 0));
        var second = service.createObjective(actor, plan.id(), objective(null, ObjectiveKind.GROUP, "Second", 1));
        jdbc.update("UPDATE objectives SET parent_objective_id = ? WHERE id = ?", second.id(), first.id());
        assertThatThrownBy(() -> jdbc.update("UPDATE objectives SET parent_objective_id = ? WHERE id = ?",
                first.id(), second.id())).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentHierarchyUpdatesCannotCreateACycle() throws Exception {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount owner = activeSpecialist("plan-cycle-race@example.org", now);
        users.saveAndFlush(owner);
        Student student = assignedStudent(owner, "PLAN-CYCLE-RACE-1", now);
        AuthenticatedUser actor = actor(owner);
        var plan = service.create(actor, request(student.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));
        var first = service.createObjective(actor, plan.id(), objective(null, ObjectiveKind.GROUP, "First", 0));
        var second = service.createObjective(actor, plan.id(), objective(null, ObjectiveKind.GROUP, "Second", 1));

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> firstUpdate = executor.submit(() -> attemptParentUpdate(barrier, first.id(), second.id()));
            Future<Boolean> secondUpdate = executor.submit(() -> attemptParentUpdate(barrier, second.id(), first.id()));
            assertThat(List.of(firstUpdate.get(), secondUpdate.get())).containsExactlyInAnyOrder(true, false);
            assertThat(objectives.findTop501ByEducationPlanIdOrderByDisplayOrderAscIdAsc(plan.id()))
                    .filteredOn(objective -> objective.getParentObjectiveId() != null)
                    .hasSize(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void appendsDatedProgressWithoutInventingScoresAndArchivesPlansReadOnly() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount owner = activeSpecialist("plan-progress@example.org", now);
        users.saveAndFlush(owner);
        Student student = assignedStudent(owner, "PLAN-PROGRESS-1", now);
        AuthenticatedUser actor = actor(owner);
        var created = service.create(actor, request(student.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));
        var objective = service.createObjective(actor, created.id(),
                objective(null, ObjectiveKind.INDIVIDUAL, "Reading", 0));
        EducationPlan plan = plans.findById(created.id()).orElseThrow();
        plan.transitionTo(EducationPlanStatus.ACTIVE, now.plusSeconds(10));
        plans.flush();

        var entry = service.addProgress(actor, objective.id(), new CreateProgressEntryRequest(
                LocalDate.of(2026, 2, 3), "Read five words with prompting.", "Observation in session notes."));
        assertThat(entry.observedOn()).isEqualTo(LocalDate.of(2026, 2, 3));
        assertThat(service.progressHistory(actor, objective.id(), 0, 10).getContent())
                .extracting(response -> response.id()).containsExactly(entry.id());

        EducationPlan current = plans.findById(created.id()).orElseThrow();
        current.transitionTo(EducationPlanStatus.COMPLETED, now.plusSeconds(20));
        plans.flush();
        var completed = service.get(actor, created.id());
        var archived = service.transition(actor, created.id(), new PlanTransitionRequest(
                PlanTransitionAction.ARCHIVE, completed.version()));
        assertThat(archived.status()).isEqualTo(EducationPlanStatus.ARCHIVED);
        assertThatThrownBy(() -> service.update(actor, archived.id(), update(archived.version())))
                .isInstanceOf(ApiException.class);
        assertThat(progress.count()).isEqualTo(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentPlanUpdatesWithSameVersionProduceOneConflict() throws Exception {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount owner = activeSpecialist("plan-race@example.org", now);
        users.saveAndFlush(owner);
        Student student = assignedStudent(owner, "PLAN-RACE-1", now);
        AuthenticatedUser actor = actor(owner);
        var created = service.create(actor, request(student.getId(), EducationPlanType.INDIVIDUAL_EDUCATIONAL));
        UpdateEducationPlanRequest update = update(created.version());
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(() -> attemptUpdate(barrier, actor, created.id(), update));
            Future<Boolean> second = executor.submit(() -> attemptUpdate(barrier, actor, created.id(), update));
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
            assertThat(plans.findById(created.id()).orElseThrow().getVersion()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean attemptUpdate(CyclicBarrier barrier, AuthenticatedUser actor, UUID planId,
                                  UpdateEducationPlanRequest request) throws Exception {
        barrier.await();
        try {
            service.update(actor, planId, request);
            return true;
        } catch (ApiException exception) {
            if ("CONCURRENT_UPDATE".equals(exception.getCode())) {
                return false;
            }
            throw exception;
        }
    }

    private boolean attemptParentUpdate(CyclicBarrier barrier, UUID objectiveId, UUID parentId) throws Exception {
        barrier.await();
        try {
            jdbc.update("UPDATE objectives SET parent_objective_id = ? WHERE id = ?", parentId, objectiveId);
            return true;
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            return false;
        }
    }

    private Student assignedStudent(UserAccount specialist, String registrationCode, Instant now) {
        Student student = students.saveAndFlush(new Student(registrationCode, "Fictional", "Learner",
                LocalDate.of(2014, 1, 1), StudentStatus.CES, null, specialist.getId(), now));
        assignments.saveAndFlush(new StudentSpecialistAssignment(student, specialist.getId(), specialist.getId(), now));
        return student;
    }

    private CreateEducationPlanRequest request(UUID studentId, EducationPlanType type) {
        return new CreateEducationPlanRequest(studentId, type, "Learning plan", "Plan description",
                "2026-2027", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
    }

    private UpdateEducationPlanRequest update(long version) {
        return new UpdateEducationPlanRequest(EducationPlanType.INDIVIDUAL_EDUCATIONAL, "Updated plan", "Description",
                "2026-2027", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), version);
    }

    private CreateObjectiveRequest objective(UUID parentId, ObjectiveKind kind, String title, int order) {
        return new CreateObjectiveRequest(parentId, kind, title, "", order, LocalDate.of(2026, 10, 1));
    }

    private AuthenticatedUser actor(UserAccount account) {
        return new AuthenticatedUser(account.getId(), account.getEmail(), account.getDisplayName(), "hash",
                account.getRole());
    }

    private UserAccount activeSpecialist(String email, Instant now) {
        UserAccount account = UserAccount.pendingRegistration(email, "hash", "Specialist", now);
        account.verifyEmail(now);
        account.changeRole(Role.PSYCHOLOGIST, now);
        return account;
    }
}
