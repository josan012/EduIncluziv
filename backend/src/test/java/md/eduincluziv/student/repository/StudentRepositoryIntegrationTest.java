package md.eduincluziv.student.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import jakarta.persistence.EntityManager;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.entity.SchoolClass;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.entity.StudentSpecialistAssignment;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.student.service.StudentService;
import md.eduincluziv.assessment.service.AssessmentService;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.dto.CreateAssessmentRequest;
import md.eduincluziv.assessment.dto.UpdateAssessmentRequest;
import md.eduincluziv.assessment.validator.AssessmentValidator;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.assessment.mapper.AssessmentMapper;
import md.eduincluziv.session.service.ProfessionalSessionService;
import md.eduincluziv.session.domain.ActivityType;
import md.eduincluziv.session.domain.SessionType;
import md.eduincluziv.session.dto.ProfessionalSessionRequest;
import md.eduincluziv.session.dto.UpdateProfessionalSessionRequest;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import md.eduincluziv.session.repository.SessionParticipantRepository;
import md.eduincluziv.session.mapper.ProfessionalSessionMapper;
import md.eduincluziv.session.validator.ProfessionalSessionValidator;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.config.TimeConfiguration;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Import;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import md.eduincluziv.user.service.UserAccessService;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({StudentAccessPolicy.class, UserAccessService.class, AssessmentService.class, AssessmentValidator.class,
        AssessmentMapper.class, ProfessionalSessionService.class, ProfessionalSessionValidator.class,
        ProfessionalSessionMapper.class, StudentService.class, AuditService.class, TimeConfiguration.class})
@Testcontainers
class StudentRepositoryIntegrationTest {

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

    @Autowired private StudentRepository students;
    @Autowired private SchoolClassRepository classes;
    @Autowired private StudentSpecialistAssignmentRepository assignments;
    @Autowired private UserAccountRepository users;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;
    @Autowired private StudentAccessPolicy accessPolicy;
    @Autowired private AssessmentService assessmentService;
    @Autowired private ProfessionalSessionService sessionService;
    @Autowired private ProfessionalSessionRepository professionalSessions;
    @Autowired private SessionParticipantRepository sessionParticipants;
    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private StudentService studentService;

    @Test
    void returnsOnlyAssignedStudentsAndEnforcesFiltersAndArchiveVisibility() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount specialist = activeSpecialist("specialist@example.org", now);
        UserAccount otherSpecialist = activeSpecialist("other@example.org", now);
        users.saveAllAndFlush(java.util.List.of(specialist, otherSpecialist));
        SchoolClass schoolClass = classes.saveAndFlush(new SchoolClass("VII A", "2025-2026", now));
        Student student = students.saveAndFlush(new Student("STU-100", "Ada", "Ionescu",
                LocalDate.of(2014, 5, 1), StudentStatus.CES, schoolClass, specialist.getId(), now));
        StudentSpecialistAssignment assignment = assignments.saveAndFlush(
                new StudentSpecialistAssignment(student, specialist.getId(), specialist.getId(), now));

        Page<Student> assigned = students.findAssignedStudents(specialist.getId(), "%ada%", StudentStatus.CES,
                schoolClass.getId(), false, PageRequest.of(0, 25));
        Page<Student> unassigned = students.findAssignedStudents(otherSpecialist.getId(), null, null,
                null, false, PageRequest.of(0, 25));

        assertThat(assigned.getTotalElements()).isEqualTo(1);
        assertThat(assigned.getContent().getFirst().getSchoolClass().getName()).isEqualTo("VII A");
        assertThat(unassigned.getTotalElements()).isZero();

        student.archive(specialist.getId(), now.plusSeconds(30));
        students.flush();
        assertThat(students.findAssignedStudents(specialist.getId(), null, null,
                null, false, PageRequest.of(0, 25)).getTotalElements()).isZero();
        assertThat(students.findAssignedStudents(specialist.getId(), null, null,
                null, true, PageRequest.of(0, 25)).getTotalElements()).isEqualTo(1);
        assertThat(students.findById(student.getId())).isPresent();
        assertThat(students.findById(student.getId()).orElseThrow().getSchoolClass().getId()).isEqualTo(schoolClass.getId());

        assignment.revoke(specialist.getId(), now.plusSeconds(60));
        assignments.flush();
        assertThat(assignments.hasActiveAssignment(student.getId(), specialist.getId())).isFalse();
        assertThat(students.findAssignedStudents(specialist.getId(), null, null,
                null, true, PageRequest.of(0, 25)).getTotalElements()).isZero();
    }

    @Test
    void registryQueryForPsychologistsIncludesStudentsWithoutTheirOwnAssignment() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount psychologist = activeSpecialist("registry-psychologist@example.org", now);
        UserAccount creator = activeSpecialist("registry-creator@example.org", now);
        users.saveAllAndFlush(List.of(psychologist, creator));
        Student unassigned = students.saveAndFlush(new Student("REG-UNASSIGNED", "Ana", "Popa",
                LocalDate.of(2014, 2, 1), StudentStatus.NORMAL, null, creator.getId(), now));

        Page<Student> allVisible = students.findAllVisibleStudents(null, null, null, false,
                PageRequest.of(0, 25));
        Page<Student> assignedOnly = students.findAssignedStudents(psychologist.getId(), null, null, null,
                false, PageRequest.of(0, 25));

        assertThat(allVisible.getContent()).extracting(Student::getId).containsExactly(unassigned.getId());
        assertThat(assignedOnly.getTotalElements()).isZero();
    }

    @Test
    void dashboardStatusAggregateIncludesAllActiveStudentsAndExcludesArchivedStudents() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount specialist = activeSpecialist("dashboard-specialist@example.org", now);
        UserAccount creator = activeSpecialist("dashboard-creator@example.org", now);
        users.saveAllAndFlush(List.of(specialist, creator));
        Student assignedCes = new Student("DASH-CES-ASSIGNED", "Ana", "Popa",
                LocalDate.of(2014, 2, 1), StudentStatus.CES, null, creator.getId(), now);
        Student unassignedCes = new Student("DASH-CES-UNASSIGNED", "Ion", "Popa",
                LocalDate.of(2014, 3, 1), StudentStatus.CES, null, creator.getId(), now);
        Student unassignedAtRisk = new Student("DASH-RISK-UNASSIGNED", "Maria", "Rusu",
                LocalDate.of(2014, 4, 1), StudentStatus.AT_RISK, null, creator.getId(), now);
        Student unassignedNormal = new Student("DASH-NORMAL-UNASSIGNED", "Victor", "Rusu",
                LocalDate.of(2014, 5, 1), StudentStatus.NORMAL, null, creator.getId(), now);
        Student archivedCes = new Student("DASH-CES-ARCHIVED", "Elena", "Rusu",
                LocalDate.of(2014, 6, 1), StudentStatus.CES, null, creator.getId(), now);
        archivedCes.archive(creator.getId(), now.plusSeconds(1));
        students.saveAllAndFlush(List.of(assignedCes, unassignedCes, unassignedAtRisk, unassignedNormal, archivedCes));
        assignments.saveAndFlush(new StudentSpecialistAssignment(assignedCes, specialist.getId(), creator.getId(), now));

        List<StudentStatusCountProjection> counts = students.countActiveByStatus();

        assertThat(counts)
                .extracting(StudentStatusCountProjection::getStatus, StudentStatusCountProjection::getCount)
                .containsExactlyInAnyOrder(
                        tuple(StudentStatus.CES, 2L),
                        tuple(StudentStatus.AT_RISK, 1L),
                        tuple(StudentStatus.NORMAL, 1L));
    }

    @Test
    void enforcesRegistrationCodeUniquenessCaseInsensitivelyInPostgres() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount specialist = activeSpecialist("unique@example.org", now);
        users.saveAndFlush(specialist);
        students.saveAndFlush(new Student("REG-CASE", "Ana", "Popa", LocalDate.of(2013, 1, 1),
                StudentStatus.NORMAL, null, specialist.getId(), now));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO students (id, registration_code, first_name, last_name, date_of_birth, status,
                    created_by_user_id, created_at, updated_at, version)
                VALUES (?, 'reg-case', 'Ion', 'Popa', DATE '2013-01-01', 'NORMAL', ?, ?, ?, 0)
                """, UUID.randomUUID(), specialist.getId(), java.sql.Timestamp.from(now), java.sql.Timestamp.from(now)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsStudentStatusesOutsideTheDatabaseConstraint() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount specialist = activeSpecialist("invalid-status@example.org", now);
        users.saveAndFlush(specialist);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO students (id, registration_code, first_name, last_name, date_of_birth, status,
                    created_by_user_id, created_at, updated_at, version)
                VALUES (?, 'REG-INVALID', 'Ana', 'Popa', DATE '2013-01-01', 'UNKNOWN', ?, ?, ?, 0)
                """, UUID.randomUUID(), specialist.getId(), java.sql.Timestamp.from(now), java.sql.Timestamp.from(now)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void mapsStudentPagesWithoutPerRowClassQueries() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount specialist = activeSpecialist("query-count@example.org", now);
        users.saveAndFlush(specialist);
        for (int index = 0; index < 3; index++) {
            SchoolClass schoolClass = classes.saveAndFlush(new SchoolClass("Class " + index, "2025-2026", now));
            Student student = students.saveAndFlush(new Student("REG-QUERY-" + index, "Ana" + index, "Popa",
                    LocalDate.of(2013, 1, 1), StudentStatus.NORMAL, schoolClass, specialist.getId(), now));
            assignments.saveAndFlush(new StudentSpecialistAssignment(
                    student, specialist.getId(), specialist.getId(), now));
        }
        entityManager.clear();
        SessionFactory sessionFactory = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class);
        Statistics statistics = sessionFactory.getStatistics();
        statistics.clear();

        Page<Student> page = students.findAssignedStudents(specialist.getId(), null, null, null, false,
                PageRequest.of(0, 2));
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(student -> student.getSchoolClass().getName())
                .containsExactly("Class 0", "Class 1");

        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(2);
    }

    @Test
    void databaseBackedPolicyDeniesNoRoleSuspendedAndAdministratorStudentAccess() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount noRole = UserAccount.pendingRegistration("no-role@example.org", "hash", "No Role", now);
        noRole.verifyEmail(now);
        UserAccount suspended = activeSpecialist("suspended@example.org", now);
        suspended.suspend(now.plusSeconds(1));
        UserAccount administrator = UserAccount.initialAdministrator("admin@example.org", "hash", "Admin", now);
        users.saveAllAndFlush(java.util.List.of(noRole, suspended, administrator));

        assertDenied(noRole, Role.NO_ROLE);
        assertDenied(suspended, Role.PSYCHOLOGIST);
        assertDenied(administrator, Role.ADMIN);
    }

    @Test
    void assessmentHistorySupportsStapReassessmentFiltersAndResourceAuthorization() {
        Instant now = Instant.parse("2026-03-01T10:00:00Z");
        UserAccount specialist = activeSpecialist("assessment-owner@example.org", now);
        UserAccount other = activeSpecialist("assessment-other@example.org", now);
        users.saveAllAndFlush(List.of(specialist, other));
        Student student = assignedStudent(specialist, "ASSESS-1", now);
        AuthenticatedUser actor = actor(specialist);
        var initial = assessmentService.create(actor, new CreateAssessmentRequest(student.getId(), AssessmentType.STAP,
                LocalDate.of(2026, 1, 10), "Initial result", "Sensitive observation", "Recommendation",
                null, LocalDate.of(2026, 7, 10)));
        var reassessment = assessmentService.create(actor, new CreateAssessmentRequest(student.getId(),
                AssessmentType.STAP_REASSESSMENT, LocalDate.of(2026, 3, 1), "Follow-up result", null, null,
                initial.id(), null));

        assertThat(reassessment.previousAssessmentId()).isEqualTo(initial.id());
        assertThat(reassessment.professionalObservations()).isEmpty();
        var history = assessmentService.findHistory(actor, student.getId(), AssessmentType.STAP_REASSESSMENT,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 1), false, 0, 25);
        assertThat(history.getTotalElements()).isEqualTo(1);
        assertThat(history.getContent().getFirst().id()).isEqualTo(reassessment.id());
        assertThat(assessmentService.get(actor, initial.id()).professionalObservations()).isEqualTo("Sensitive observation");
        var updated = assessmentService.update(actor, initial.id(), new UpdateAssessmentRequest(AssessmentType.STAP,
                LocalDate.of(2026, 1, 10), "Updated result", "Sensitive observation", "Recommendation",
                null, LocalDate.of(2026, 7, 10), initial.version()));
        assertThat(updated.results()).isEqualTo("Updated result");
        assertThat(updated.version()).isPositive();
        assertThat(assessmentService.findHistory(actor(other), null, null, null, null, false, 0, 25)
                .getTotalElements()).isZero();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> assessmentService.get(actor(other), initial.id()))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> assessmentService.update(actor(other), initial.id(),
                        new UpdateAssessmentRequest(AssessmentType.STAP, LocalDate.of(2026, 1, 10), "Changed",
                                null, null, null, null, initial.version())))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> assessmentService.archive(actor(other), initial.id()))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);

        assignments.saveAndFlush(new StudentSpecialistAssignment(student, other.getId(), specialist.getId(), now));
        assertThat(assessmentService.findHistory(actor(other), student.getId(), null, null, null, false, 0, 25)
                .getTotalElements()).isEqualTo(2);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> assessmentService.update(actor(other), initial.id(),
                        new UpdateAssessmentRequest(AssessmentType.STAP, LocalDate.of(2026, 1, 10), "Changed",
                                null, null, null, null, initial.version())))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> assessmentService.archive(actor(other), initial.id()))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> assessmentService.update(actor, initial.id(),
                        new UpdateAssessmentRequest(AssessmentType.STAP, LocalDate.of(2026, 1, 10), "Stale update",
                                null, null, null, null, initial.version())))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode()).isEqualTo("CONCURRENT_UPDATE");

        UserAccount administrator = UserAccount.initialAdministrator("assessment-admin@example.org", "hash", "Admin", now);
        users.saveAndFlush(administrator);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> assessmentService.get(actor(administrator), initial.id()))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);

        assessmentService.archive(actor, initial.id());
        assertThat(assessmentService.get(actor, initial.id()).archivedAt()).isNotNull();
        assertThat(assessmentService.findHistory(actor, student.getId(), null, null, null, false, 0, 25)
                .getContent()).extracting(response -> response.id()).doesNotContain(initial.id());
        assertThat(assessmentService.findHistory(actor, student.getId(), null, null, null, true, 0, 25)
                .getContent()).extracting(response -> response.id()).contains(initial.id());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> assessmentService.update(actor, initial.id(),
                        new UpdateAssessmentRequest(AssessmentType.STAP, LocalDate.of(2026, 1, 10), "Changed",
                                null, null, null, null, updated.version())))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode()).isEqualTo("ASSESSMENT_ARCHIVED");
    }

    @Test
    void psychologistSessionsAllowUnassignedStudentsAndStatisticsUseDatabaseAggregates() {
        Instant now = Instant.parse("2026-03-01T10:00:00Z");
        UserAccount specialist = activeSpecialist("session-owner@example.org", now);
        UserAccount other = activeSpecialist("session-other@example.org", now);
        UserAccount outsider = activeSpecialist("session-outsider@example.org", now);
        users.saveAllAndFlush(List.of(specialist, other, outsider));
        Student first = assignedStudent(specialist, "SESSION-1", now);
        Student second = assignedStudent(specialist, "SESSION-2", now);
        Student outOfScope = students.saveAndFlush(new Student("SESSION-3", "Fictional", "Unassigned",
                LocalDate.of(2013, 1, 1), StudentStatus.CES, null, other.getId(), now));
        assignments.saveAllAndFlush(List.of(
                new StudentSpecialistAssignment(first, other.getId(), other.getId(), now),
                new StudentSpecialistAssignment(second, other.getId(), other.getId(), now)));
        AuthenticatedUser actor = actor(specialist);
        ProfessionalSessionRequest individual = sessionRequest(SessionType.INDIVIDUAL,
                ActivityType.PSYCHOLOGICAL_COUNSELING, List.of(first.getId()));
        ProfessionalSessionRequest group = sessionRequest(SessionType.GROUP,
                ActivityType.EDUCATIONAL_ACTIVITY, List.of(first.getId(), second.getId()));

        var individualResponse = sessionService.create(actor, individual);
        var groupResponse = sessionService.create(actor, group);
        var updatedIndividual = sessionService.update(actor, individualResponse.id(),
                sessionUpdateRequest(individualResponse.version(), SessionType.INDIVIDUAL,
                        ActivityType.COGNITIVE_STIMULATION, List.of(first.getId())));
        var stats = sessionService.statistics(actor, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null);

        assertThat(individualResponse.participantIds()).containsExactly(first.getId());
        assertThat(individualResponse.participants()).singleElement().satisfies(participant -> {
            assertThat(participant.id()).isEqualTo(first.getId());
            assertThat(participant.firstName()).isEqualTo("Fictional");
            assertThat(participant.lastName()).isEqualTo("Beneficiary");
            assertThat(participant.registrationCode()).isEqualTo("SESSION-1");
        });
        assertThat(groupResponse.participantIds()).containsExactly(first.getId(), second.getId());
        assertThat(updatedIndividual.activityType()).isEqualTo(ActivityType.COGNITIVE_STIMULATION);
        assertThat(updatedIndividual.version()).isPositive();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.update(actor, individualResponse.id(),
                        sessionUpdateRequest(individualResponse.version(), SessionType.INDIVIDUAL,
                                ActivityType.COGNITIVE_STIMULATION, List.of(first.getId()))))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode()).isEqualTo("CONCURRENT_UPDATE");
        assertThat(stats.numberOfSessions()).isEqualTo(2);
        assertThat(stats.numberOfIndividualSessions()).isEqualTo(1);
        assertThat(stats.numberOfGroupSessions()).isEqualTo(1);
        assertThat(stats.numberOfUniqueParticipants()).isEqualTo(2);
        assertThat(stats.totalParticipantSessionAssociations()).isEqualTo(3);
        assertThat(stats.averageSessionParticipationsPerBeneficiary()).isEqualByComparingTo("1.50");
        assertThat(sessionService.findStudentHistory(actor, first.getId(), 0, 25).getTotalElements()).isEqualTo(2);
        assertThat(sessionService.findOwned(actor, null, null, ActivityType.EDUCATIONAL_ACTIVITY, 0, 25)
                .getTotalElements()).isEqualTo(1);
        assertThat(sessionService.get(actor(other), groupResponse.id()).id()).isEqualTo(groupResponse.id());
        assertThat(sessionService.findStudentHistory(actor(other), first.getId(), 0, 25).getTotalElements()).isEqualTo(2);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.get(actor(outsider), groupResponse.id()))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.findStudentHistory(actor(outsider),
                        first.getId(), 0, 25))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(sessionService.findOwned(actor(outsider), null, null, null, 0, 25).getTotalElements()).isZero();
        assertThat(sessionService.statistics(actor(outsider), null, null, null).numberOfSessions()).isZero();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.update(actor(other), groupResponse.id(),
                        sessionUpdateRequest(groupResponse.version(), SessionType.GROUP,
                                ActivityType.EDUCATIONAL_ACTIVITY, List.of(first.getId(), second.getId()))))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.archive(actor(other), groupResponse.id()))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(sessionService.findOwned(actor(other), null, null, null, 0, 25).getTotalElements()).isZero();
        assertThat(sessionService.statistics(actor(other), null, null, null).numberOfSessions()).isZero();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.create(actor, sessionRequest(
                SessionType.GROUP, ActivityType.EDUCATIONAL_ACTIVITY, List.of(first.getId(), first.getId()))))
                .isInstanceOf(ApiException.class);
        assertThat(professionalSessions.count()).isEqualTo(2);

        sessionService.archive(actor, individualResponse.id());
        assertThat(sessionService.findOwned(actor, null, null, null, 0, 25).getTotalElements()).isEqualTo(1);
        assertThat(sessionService.statistics(actor, null, null, null).numberOfSessions()).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.get(actor, individualResponse.id()))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);

        long before = professionalSessions.count();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.create(actor, sessionRequest(
                SessionType.GROUP, ActivityType.EDUCATIONAL_ACTIVITY, List.of(first.getId()))))
                .isInstanceOf(ApiException.class);
        assertThat(professionalSessions.count()).isEqualTo(before);
        ProfessionalSessionRequest invalidDuration = new ProfessionalSessionRequest(SessionType.INDIVIDUAL,
                ActivityType.EDUCATIONAL_ACTIVITY, LocalDate.of(2026, 3, 1), LocalTime.of(9, 30), 0,
                null, null, "Invalid duration", "Fictional description", null, List.of(first.getId()));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.create(actor, invalidDuration))
                .isInstanceOf(ApiException.class);
        assertThat(professionalSessions.count()).isEqualTo(before);
        var crossAssignedGroup = sessionService.create(actor, sessionRequest(
                SessionType.GROUP, ActivityType.EDUCATIONAL_ACTIVITY, List.of(first.getId(), outOfScope.getId())));
        assertThat(crossAssignedGroup.participantIds()).containsExactly(first.getId(), outOfScope.getId());
        assertThat(professionalSessions.count()).isEqualTo(before + 1);

        assignments.findAll().stream().filter(a -> a.getStudent().getId().equals(second.getId()))
                .findFirst().orElseThrow().revoke(specialist.getId(), now.plusSeconds(5));
        assignments.flush();
        assertThat(sessionService.findOwned(actor, null, null, null, 0, 25).getTotalElements()).isEqualTo(2);
        assertThat(sessionService.statistics(actor, null, null, null).numberOfSessions()).isEqualTo(2);
        assertThat(sessionService.get(actor, groupResponse.id()).id()).isEqualTo(groupResponse.id());
        assertThat(sessionService.findStudentHistory(actor, first.getId(), 0, 25).getTotalElements()).isZero();
    }

    @Test
    void sessionHistoryAndReportScopesKeepActiveAssignmentsForArchivedParticipants() {
        Instant now = Instant.parse("2026-03-01T10:00:00Z");
        UserAccount specialist = UserAccount.pendingRegistration("archived-participant@example.org", "hash",
                "Specialist", now);
        specialist.verifyEmail(now);
        specialist.changeRole(Role.SUPPORT_TEACHER, now);
        users.saveAndFlush(specialist);
        Student visibleStudent = assignedStudent(specialist, "SESSION-ARCHIVE-VISIBLE", now);
        Student subsequentlyArchived = assignedStudent(specialist, "SESSION-ARCHIVE-SECOND", now);
        AuthenticatedUser actor = actor(specialist);
        var group = sessionService.create(actor, sessionRequest(SessionType.GROUP,
                ActivityType.EDUCATIONAL_ACTIVITY, List.of(visibleStudent.getId(), subsequentlyArchived.getId())));

        studentService.archive(actor, subsequentlyArchived.getId());

        assertThat(sessionService.findOwned(actor, null, null, null, 0, 25).getTotalElements()).isEqualTo(1);
        assertThat(sessionService.findStudentHistory(actor, visibleStudent.getId(), 0, 25).getTotalElements())
                .isEqualTo(1);
        assertThat(sessionService.countReportableByStudentAndPeriod(actor, visibleStudent.getId(),
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionService.get(actor, group.id()))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void sessionParticipantUniquenessIsEnforcedByPostgres() {
        Instant now = Instant.parse("2026-03-01T10:00:00Z");
        UserAccount specialist = activeSpecialist("session-unique@example.org", now);
        users.saveAndFlush(specialist);
        Student student = assignedStudent(specialist, "SESSION-UNIQUE", now);
        var response = sessionService.create(actor(specialist), sessionRequest(SessionType.INDIVIDUAL,
                ActivityType.COGNITIVE_STIMULATION, List.of(student.getId())));
        var session = professionalSessions.findByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(
                response.id(), specialist.getId()).orElseThrow();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sessionParticipants.saveAndFlush(
                new md.eduincluziv.session.entity.SessionParticipant(session, student.getId())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void studentScopedForeignKeysAndColumnNullabilityRemainInPostgres() {
        List<Map<String, Object>> columns = jdbc.queryForList("""
                select table_name, data_type, is_nullable
                from information_schema.columns
                where table_schema = current_schema()
                  and table_name in ('assessments', 'appointments', 'education_plans', 'session_participants')
                  and column_name = 'student_id'
                order by table_name
                """);

        assertThat(columns).extracting(row -> tuple(row.get("table_name"), row.get("data_type"), row.get("is_nullable")))
                .containsExactly(
                        tuple("appointments", "uuid", "YES"),
                        tuple("assessments", "uuid", "NO"),
                        tuple("education_plans", "uuid", "NO"),
                        tuple("session_participants", "uuid", "NO"));

        List<Map<String, Object>> foreignKeys = jdbc.queryForList("""
                select table_constraints.table_name, constraint_column_usage.table_name as referenced_table,
                       referential_constraints.delete_rule
                from information_schema.table_constraints
                join information_schema.key_column_usage using (constraint_catalog, constraint_schema, constraint_name)
                join information_schema.constraint_column_usage using (constraint_catalog, constraint_schema, constraint_name)
                join information_schema.referential_constraints using (constraint_catalog, constraint_schema, constraint_name)
                where table_constraints.constraint_type = 'FOREIGN KEY'
                  and table_constraints.table_schema = current_schema()
                  and table_constraints.table_name in ('assessments', 'appointments', 'education_plans', 'session_participants')
                  and key_column_usage.column_name = 'student_id'
                  and constraint_column_usage.table_name = 'students'
                order by table_constraints.table_name
                """);

        assertThat(foreignKeys).extracting(row -> tuple(row.get("table_name"), row.get("referenced_table"),
                        row.get("delete_rule")))
                .containsExactly(
                        tuple("appointments", "students", "NO ACTION"),
                        tuple("assessments", "students", "NO ACTION"),
                        tuple("education_plans", "students", "NO ACTION"),
                        tuple("session_participants", "students", "NO ACTION"));
        assertThat(jdbc.queryForObject("""
                select count(*) from information_schema.table_constraints
                where table_schema = current_schema() and table_name = 'session_participants'
                  and constraint_name = 'session_participants_unique_student' and constraint_type = 'UNIQUE'
                """, Integer.class)).isEqualTo(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void assignmentRevocationWaitsForAuthorizedReadToComplete() throws Exception {
        Instant now = Instant.parse("2026-03-01T10:00:00Z");
        UserAccount administrator = UserAccount.initialAdministrator("lock-admin@example.org", "hash", "Admin", now);
        UserAccount specialist = activeSpecialist("lock-specialist@example.org", now);
        users.saveAllAndFlush(List.of(administrator, specialist));
        Student student = assignedStudent(specialist, "LOCK-STUDENT", now);
        UUID assignmentId = assignments.findAll().stream()
                .filter(value -> value.getStudent().getId().equals(student.getId()))
                .map(StudentSpecialistAssignment::getId)
                .findFirst().orElseThrow();

        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        CountDownLatch accessLockHeld = new CountDownLatch(1);
        CountDownLatch releaseAccessLock = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> authorizedRead = executor.submit(() -> transactions.execute(status -> {
                accessPolicy.requireAssignedStudent(actor(specialist), student.getId());
                accessLockHeld.countDown();
                try {
                    if (!releaseAccessLock.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to release the protected access lock.");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("The protected access lock wait was interrupted.", exception);
                }
                return null;
            }));
            assertThat(accessLockHeld.await(5, TimeUnit.SECONDS)).isTrue();

            AuthenticatedUser adminActor = actor(administrator);
            Future<?> assignmentChange = executor.submit(() -> transactions.execute(status -> {
                students.findForAssignmentChange(student.getId()).orElseThrow();
                assignments.findActiveByIds(student.getId(), assignmentId).orElseThrow()
                        .revoke(adminActor.id(), Instant.parse("2026-03-01T10:00:00Z"));
                assignments.flush();
                return null;
            }));
            awaitPostgresLockWait();
            assertThat(assignmentChange).isNotDone();

            releaseAccessLock.countDown();
            authorizedRead.get(5, TimeUnit.SECONDS);
            assignmentChange.get(5, TimeUnit.SECONDS);
            assertThat(assignments.hasActiveAssignment(student.getId(), specialist.getId())).isFalse();
        } finally {
            releaseAccessLock.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
            transactions.execute(status -> {
                assignments.deleteById(assignmentId);
                students.deleteById(student.getId());
                users.deleteAllById(List.of(administrator.getId(), specialist.getId()));
                return null;
            });
        }
    }

    private void awaitPostgresLockWait() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Integer lockWaiters = jdbc.queryForObject("""
                    select count(*) from pg_stat_activity
                    where datname = current_database() and pid <> pg_backend_pid()
                      and state = 'active' and wait_event_type = 'Lock'
                    """, Integer.class);
            if (lockWaiters != null && lockWaiters > 0) {
                return;
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("The assignment transaction did not wait on the protected Student row lock.");
    }

    private Student assignedStudent(UserAccount specialist, String code, Instant now) {
        Student student = students.saveAndFlush(new Student(code, "Fictional", "Beneficiary",
                LocalDate.of(2013, 1, 1), StudentStatus.CES, null, specialist.getId(), now));
        assignments.saveAndFlush(new StudentSpecialistAssignment(student, specialist.getId(), specialist.getId(), now));
        return student;
    }

    private AuthenticatedUser actor(UserAccount account) {
        return new AuthenticatedUser(account.getId(), account.getEmail(), account.getDisplayName(), "hash",
                account.getRole());
    }

    private ProfessionalSessionRequest sessionRequest(SessionType type, ActivityType activity, List<UUID> studentIds) {
        return new ProfessionalSessionRequest(type, activity, LocalDate.of(2026, 3, 1), LocalTime.of(9, 30), 45,
                "Mathematics", "Teacher One", "Learning activity", "Fictional session description",
                "Confidential professional observation", studentIds);
    }

    private UpdateProfessionalSessionRequest sessionUpdateRequest(long version, SessionType type,
                                                                   ActivityType activity, List<UUID> studentIds) {
        return new UpdateProfessionalSessionRequest(type, activity, LocalDate.of(2026, 3, 1), LocalTime.of(9, 30),
                45, "Mathematics", "Teacher One", "Learning activity", "Fictional session description",
                "Confidential professional observation", studentIds, version);
    }

    private void assertDenied(UserAccount account, Role role) {
        AuthenticatedUser actor = new AuthenticatedUser(
                account.getId(), account.getEmail(), account.getDisplayName(), "hash", role);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> accessPolicy.requireProfessional(actor))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    private UserAccount activeSpecialist(String email, Instant now) {
        UserAccount account = UserAccount.pendingRegistration(email, "hash", "Specialist", now);
        account.verifyEmail(now);
        account.changeRole(Role.PSYCHOLOGIST, now);
        return account;
    }
}
