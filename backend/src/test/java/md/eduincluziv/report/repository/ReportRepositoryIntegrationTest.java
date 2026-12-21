package md.eduincluziv.report.repository;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.assessment.api.AssessmentReportStatisticsQuery;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.entity.Assessment;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportStatus;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.entity.ReportRecord;
import md.eduincluziv.session.domain.ActivityType;
import md.eduincluziv.session.domain.SessionType;
import md.eduincluziv.session.api.SessionReportStatisticsQuery;
import md.eduincluziv.session.entity.ProfessionalSession;
import md.eduincluziv.session.entity.SessionParticipant;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import md.eduincluziv.session.repository.SessionParticipantRepository;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.entity.StudentSpecialistAssignment;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.common.security.ActorIdentity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
class ReportRepositoryIntegrationTest {
    @Container private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void configure(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.flyway.enabled", () -> true);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }
    @Autowired private ReportRepository reports;
    @Autowired private StudentRepository students;
    @Autowired private StudentSpecialistAssignmentRepository assignments;
    @Autowired private UserAccountRepository users;
    @Autowired private AssessmentRepository assessments;
    @Autowired private ProfessionalSessionRepository sessions;
    @Autowired private SessionParticipantRepository participants;
    @Autowired private AssessmentReportStatisticsQuery assessmentStatistics;
    @Autowired private SessionReportStatisticsQuery sessionStatistics;

    @Transactional
    @Test void reportMetadataPersistsAndAggregateCountsRespectAssignmentForEveryGroupParticipant() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UserAccount specialist = activeSpecialist("report-integration@example.org", now);
        users.saveAndFlush(specialist);
        Student first = student(specialist, "REPORT-1", now);
        Student second = student(specialist, "REPORT-2", now);
        StudentSpecialistAssignment secondAssignment = assignments.findHistoryByStudentId(second.getId()).getFirst();
        assessments.saveAndFlush(new Assessment(first.getId(), specialist.getId(), AssessmentType.PSYCHOLOGICAL,
                LocalDate.of(2026, 3, 1), "count only", "", "", null, null, now));
        ProfessionalSession individual = sessions.saveAndFlush(new ProfessionalSession(specialist.getId(),
                SessionType.INDIVIDUAL, ActivityType.PSYCHOLOGICAL_COUNSELING, LocalDate.of(2026, 3, 2),
                LocalTime.of(9, 0), 45, null, null, "Topic", "Summary", "", now));
        ProfessionalSession group = sessions.saveAndFlush(new ProfessionalSession(specialist.getId(),
                SessionType.GROUP, ActivityType.EDUCATIONAL_ACTIVITY, LocalDate.of(2026, 3, 3),
                LocalTime.of(10, 0), 45, null, null, "Topic", "Summary", "", now));
        participants.saveAllAndFlush(List.of(new SessionParticipant(individual, first.getId()),
                new SessionParticipant(group, first.getId()), new SessionParticipant(group, second.getId())));

        ActorIdentity actor = specialist::getId;
        assertThat(assessmentStatistics.countReportableByStudentAndPeriod(actor, first.getId(),
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))).isEqualTo(1);
        assertThat(sessionStatistics.countReportableByStudentAndPeriod(actor, first.getId(),
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))).isEqualTo(2);

        secondAssignment.revoke(specialist.getId(), now.plusSeconds(1));
        assignments.flush();
        assertThat(sessionStatistics.countReportableByStudentAndPeriod(actor, first.getId(),
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))).isEqualTo(1);

        ReportRecord report = reports.saveAndFlush(new ReportRecord(ReportType.PSYCHOLOGICAL, ReportPeriod.MONTHLY,
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), "2025-2026", first.getId(),
                specialist.getId(), now, UUID.randomUUID().toString()));
        assertThat(reports.findByIdAndStatus(report.getId(), ReportStatus.READY)).isPresent();
        assertThat(reports.findAllArtifactStorageKeyBy()).contains(report.getArtifactStorageKey());
    }

    private UserAccount activeSpecialist(String email, Instant now) {
        UserAccount account = UserAccount.pendingRegistration(email, "hash", "Report Specialist", now);
        account.verifyEmail(now); account.changeRole(Role.PSYCHOLOGIST, now); return account;
    }
    private Student student(UserAccount account, String code, Instant now) {
        Student student = students.saveAndFlush(new Student(code, "Fictional", "Student", LocalDate.of(2014, 1, 1),
                StudentStatus.CES, null, account.getId(), now));
        assignments.saveAndFlush(new StudentSpecialistAssignment(student, account.getId(), account.getId(), now));
        return student;
    }
}
