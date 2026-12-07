package md.eduincluziv.appointment.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import jakarta.persistence.EntityManager;
import md.eduincluziv.appointment.config.InstitutionalCalendar;
import md.eduincluziv.appointment.domain.AppointmentActivityType;
import md.eduincluziv.appointment.domain.AppointmentSchedulePlanner;
import md.eduincluziv.appointment.domain.SingleAppointmentScheduleStrategy;
import md.eduincluziv.appointment.domain.WeeklyAppointmentScheduleStrategy;
import md.eduincluziv.appointment.dto.CreateAppointmentRequest;
import md.eduincluziv.appointment.dto.RecurrenceRequest;
import md.eduincluziv.appointment.dto.UpdateAppointmentRequest;
import md.eduincluziv.appointment.entity.Appointment;
import md.eduincluziv.appointment.infrastructure.PostgresAppointmentConflictLock;
import md.eduincluziv.appointment.mapper.AppointmentMapper;
import md.eduincluziv.appointment.service.AppointmentService;
import md.eduincluziv.appointment.validator.AppointmentAccessValidator;
import md.eduincluziv.appointment.validator.AppointmentConflictValidator;
import md.eduincluziv.appointment.validator.AppointmentRecurrenceValidator;
import md.eduincluziv.appointment.validator.AppointmentTimeValidator;
import md.eduincluziv.appointment.validator.AppointmentValidationChain;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.config.TimeConfiguration;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({AppointmentService.class, AppointmentMapper.class, AppointmentValidationChain.class,
        AppointmentTimeValidator.class, AppointmentRecurrenceValidator.class, AppointmentAccessValidator.class,
        AppointmentConflictValidator.class, AppointmentSchedulePlanner.class,
        SingleAppointmentScheduleStrategy.class, WeeklyAppointmentScheduleStrategy.class,
        InstitutionalCalendar.class, PostgresAppointmentConflictLock.class,
        StudentAccessPolicy.class, UserAccessService.class, AuditService.class, TimeConfiguration.class})
@Testcontainers(disabledWithoutDocker = true)
class AppointmentIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.flyway.enabled", () -> true);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        properties.add("APPLICATION_TIME_ZONE", () -> "Europe/Chisinau");
    }

    @Autowired private AppointmentService appointmentService;
    @Autowired private AppointmentRepository appointments;
    @Autowired private RecurrenceRuleRepository recurrenceRules;
    @Autowired private StudentRepository students;
    @Autowired private StudentSpecialistAssignmentRepository assignments;
    @Autowired private UserAccountRepository users;
    @Autowired private EntityManager entityManager;
    @Autowired private InstitutionalCalendar calendar;

    @Test
    void supportsPersonalAppointmentsConflictCancellationAndCalendarQueries() {
        Instant now = Instant.parse("2026-12-02T08:00:00Z");
        UserAccount specialist = activeSpecialist("appointment-personal@example.org", now);
        users.saveAndFlush(specialist);
        AuthenticatedUser actor = actor(specialist);
        LocalDate date = LocalDate.of(2027, 1, 12);
        LocalDateTime start = date.atTime(10, 0);
        CreateAppointmentRequest request = request(null, AppointmentActivityType.PERSONAL, start,
                start.plusMinutes(45), null);

        var created = appointmentService.create(actor, request);
        assertThat(created.occurrencesCreated()).isEqualTo(1);
        assertThat(created.firstAppointment().studentId()).isNull();
        assertThat(created.firstAppointment().recurrenceRuleId()).isNull();
        assertThat(appointmentService.get(actor, created.firstAppointment().id()).id())
                .isEqualTo(created.firstAppointment().id());

        assertThatThrownBy(() -> appointmentService.create(actor, request))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.CONFLICT);
        appointmentService.cancel(actor, created.firstAppointment().id());
        var replacement = appointmentService.create(actor, request);
        assertThat(replacement.occurrencesCreated()).isEqualTo(1);
        assertThat(appointmentService.daily(actor, date, false, 0, 100).getTotalElements()).isEqualTo(1);
        assertThat(appointmentService.daily(actor, date, true, 0, 100).getTotalElements()).isEqualTo(2);
        assertThat(appointmentService.interval(actor, date, date, false, 0, 100).getTotalElements()).isEqualTo(1);
        assertThat(appointmentService.weekly(actor, date, false, 0, 100).getTotalElements()).isEqualTo(1);
    }

    @Test
    void createsBoundedWeeklyOccurrencesAndRejectsConflictingSeriesAtomically() {
        Instant now = Instant.parse("2026-12-02T08:00:00Z");
        UserAccount specialist = activeSpecialist("appointment-recurrence@example.org", now);
        users.saveAndFlush(specialist);
        AuthenticatedUser actor = actor(specialist);
        LocalDate firstDate = LocalDate.now(calendar.zoneId()).plusDays(14);
        LocalDate secondDate = firstDate.plusWeeks(1);
        LocalDateTime firstStart = firstDate.atTime(9, 0);
        var blocker = appointmentService.create(actor, request(null, AppointmentActivityType.PERSONAL,
                secondDate.atTime(9, 30), secondDate.atTime(10, 0), null));
        long appointmentCount = appointments.count();
        long ruleCount = recurrenceRules.count();

        assertThatThrownBy(() -> appointmentService.create(actor, request(null,
                AppointmentActivityType.PERSONAL, firstStart, firstStart.plusHours(1),
                new RecurrenceRequest(firstDate.plusWeeks(2)))))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode()).isEqualTo("APPOINTMENT_CONFLICT");
        assertThat(appointments.count()).isEqualTo(appointmentCount);
        assertThat(recurrenceRules.count()).isEqualTo(ruleCount);

        appointmentService.cancel(actor, blocker.firstAppointment().id());
        var series = appointmentService.create(actor, request(null, AppointmentActivityType.PERSONAL,
                firstStart, firstStart.plusHours(1), new RecurrenceRequest(firstDate.plusWeeks(2))));
        assertThat(series.occurrencesCreated()).isEqualTo(3);
        assertThat(series.recurrenceRuleId()).isNotNull();
        assertThat(appointmentService.weekly(actor, secondDate, false, 0, 100).getTotalElements()).isEqualTo(1);
        assertThat(appointmentService.upcoming(actor, 90, 0, 100).getTotalElements()).isEqualTo(3);
    }

    @Test
    void enforcesStudentAssignmentOwnerAndExpectedVersionRules() {
        Instant now = Instant.parse("2026-12-02T08:00:00Z");
        UserAccount owner = activeSpecialist("appointment-owner@example.org", now);
        UserAccount other = activeSpecialist("appointment-other@example.org", now);
        users.saveAllAndFlush(List.of(owner, other));
        Student student = new Student("APT-ACCESS-1", "Fictional", "Student", LocalDate.of(2014, 1, 1),
                StudentStatus.CES, null, owner.getId(), now);
        students.saveAndFlush(student);
        assignments.saveAndFlush(new StudentSpecialistAssignment(student, owner.getId(), owner.getId(), now));
        AuthenticatedUser ownerActor = actor(owner);
        AuthenticatedUser otherActor = actor(other);
        LocalDateTime start = LocalDate.now(calendar.zoneId()).plusDays(10).atTime(11, 0);
        CreateAppointmentRequest request = request(student.getId(), AppointmentActivityType.PSYCHOLOGICAL_COUNSELING,
                start, start.plusMinutes(50), null);

        assertThatThrownBy(() -> appointmentService.create(otherActor, request))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        var created = appointmentService.create(ownerActor, request).firstAppointment();
        assertThatThrownBy(() -> appointmentService.get(otherActor, created.id()))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        UpdateAppointmentRequest stale = new UpdateAppointmentRequest(student.getId(),
                AppointmentActivityType.PSYCHOLOGICAL_COUNSELING, "Changed", start.plusHours(1),
                start.plusHours(2), null, null, created.version() + 1);
        assertThatThrownBy(() -> appointmentService.update(ownerActor, created.id(), stale))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getCode()).isEqualTo("CONCURRENT_UPDATE");
        assertThat(appointmentService.get(ownerActor, created.id()).title()).isEqualTo(created.title());
    }

    @Test
    void databaseExclusionConstraintPreventsOverlappingScheduledRowsAndAllowsCancelledRows() {
        Instant now = Instant.parse("2026-12-02T08:00:00Z");
        UserAccount specialist = activeSpecialist("appointment-constraint@example.org", now);
        users.saveAndFlush(specialist);
        var created = appointmentService.create(actor(specialist), request(null, AppointmentActivityType.PERSONAL,
                LocalDate.of(2027, 2, 1).atTime(9, 0), LocalDate.of(2027, 2, 1).atTime(10, 0), null));
        Appointment original = appointments.findById(created.firstAppointment().id()).orElseThrow();
        entityManager.flush();

        assertThatThrownBy(() -> appointments.saveAndFlush(new Appointment(specialist.getId(), null, null, null,
                AppointmentActivityType.PERSONAL, "Direct overlap", original.getStartsAt().plusSeconds(1),
                original.getEndsAt().plusSeconds(1), original.getTimeZoneId(), null, null, now)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void serializesConcurrentOverlappingCreatesForOneSpecialist() throws Exception {
        Instant now = Instant.parse("2026-12-02T08:00:00Z");
        UserAccount specialist = activeSpecialist("appointment-race@example.org", now);
        users.saveAndFlush(specialist);
        AuthenticatedUser actor = actor(specialist);
        LocalDateTime start = LocalDate.now(calendar.zoneId()).plusDays(20).atTime(12, 0);
        CreateAppointmentRequest request = request(null, AppointmentActivityType.PERSONAL,
                start, start.plusHours(1), null);
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(() -> attemptCreate(barrier, actor, request));
            Future<Boolean> second = executor.submit(() -> attemptCreate(barrier, actor, request));

            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
            assertThat(appointments.count()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean attemptCreate(CyclicBarrier barrier, AuthenticatedUser actor,
                                  CreateAppointmentRequest request) throws Exception {
        barrier.await();
        try {
            appointmentService.create(actor, request);
            return true;
        } catch (ApiException exception) {
            if ("APPOINTMENT_CONFLICT".equals(exception.getCode())) {
                return false;
            }
            throw exception;
        }
    }

    private CreateAppointmentRequest request(UUID studentId, AppointmentActivityType activityType,
                                             LocalDateTime startsAt, LocalDateTime endsAt,
                                             RecurrenceRequest recurrence) {
        return new CreateAppointmentRequest(studentId, activityType, "Fictional appointment", startsAt, endsAt,
                "Resource room", "Confidential appointment observation", recurrence);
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
