package md.eduincluziv.assessment.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.assessment.dto.UpdateAssessmentRequest;
import md.eduincluziv.assessment.entity.Assessment;
import md.eduincluziv.assessment.mapper.AssessmentMapper;
import md.eduincluziv.assessment.repository.AssessmentRepository;
import md.eduincluziv.assessment.validator.AssessmentValidator;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.session.domain.ActivityType;
import md.eduincluziv.session.domain.SessionType;
import md.eduincluziv.session.dto.UpdateProfessionalSessionRequest;
import md.eduincluziv.session.entity.ProfessionalSession;
import md.eduincluziv.session.mapper.ProfessionalSessionMapper;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import md.eduincluziv.session.repository.SessionParticipantRepository;
import md.eduincluziv.session.service.ProfessionalSessionService;
import md.eduincluziv.session.validator.ProfessionalSessionValidator;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.api.StudentAccessQuery;
import md.eduincluziv.student.api.StudentAccessSummary;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class Phase4VersionConflictTest {

    @Test
    void rejectsStaleAssessmentVersionBeforeChangingContent() {
        UUID specialistId = UUID.randomUUID();
        AuthenticatedUser actor = actor(specialistId);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Student student = student(specialistId, now);
        Assessment assessment = new Assessment(student.getId(), specialistId, AssessmentType.STAP,
                LocalDate.of(2026, 1, 1), "Original", "", "", null, null, now);
        AssessmentRepository assessments = mock(AssessmentRepository.class);
        StudentAccessQuery accessPolicy = mock(StudentAccessQuery.class);
        when(assessments.findById(assessment.getId())).thenReturn(Optional.of(assessment));
        when(assessments.findForUpdateByIdAndResponsibleSpecialistId(assessment.getId(), specialistId))
                .thenReturn(Optional.of(assessment));

        AssessmentService service = new AssessmentService(assessments, accessPolicy,
                new AssessmentValidator(), new AssessmentMapper(), mock(AuditRecorder.class),
                java.time.Clock.fixed(now, java.time.ZoneOffset.UTC));
        UpdateAssessmentRequest staleRequest = new UpdateAssessmentRequest(AssessmentType.STAP,
                LocalDate.of(2026, 1, 2), "Stale replacement", null, null, null, null, 1L);

        assertThatThrownBy(() -> service.update(actor, assessment.getId(), staleRequest))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.CONFLICT);
        org.assertj.core.api.Assertions.assertThat(assessment.getResults()).isEqualTo("Original");
        verify(assessments).findForUpdateByIdAndResponsibleSpecialistId(assessment.getId(), specialistId);
    }

    @Test
    void rejectsStaleProfessionalSessionVersionBeforeReplacingParticipants() {
        UUID specialistId = UUID.randomUUID();
        AuthenticatedUser actor = actor(specialistId);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Student student = student(specialistId, now);
        ProfessionalSession session = new ProfessionalSession(specialistId, SessionType.INDIVIDUAL,
                ActivityType.EDUCATIONAL_ACTIVITY, LocalDate.of(2026, 1, 1), LocalTime.of(9, 0), 30,
                null, null, "Original topic", "Original description", "", now);
        ProfessionalSessionRepository sessions = mock(ProfessionalSessionRepository.class);
        SessionParticipantRepository participants = mock(SessionParticipantRepository.class);
        StudentAccessQuery accessPolicy = mock(StudentAccessQuery.class);
        when(sessions.findByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(session.getId(), specialistId))
                .thenReturn(Optional.of(session));
        when(sessions.findForUpdateByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(session.getId(), specialistId))
                .thenReturn(Optional.of(session));
        when(participants.findStudentIdsBySessionId(session.getId())).thenReturn(List.of(student.getId()));
        when(accessPolicy.findActiveSessionStudentsForWrite(any(), eq(List.of(student.getId()))))
                .thenReturn(List.of(new StudentAccessSummary(student.getId(), student.getFirstName(),
                        student.getLastName(), student.getRegistrationCode())));

        ProfessionalSessionService service = new ProfessionalSessionService(sessions, participants,
                accessPolicy, new ProfessionalSessionValidator(), new ProfessionalSessionMapper(),
                mock(AuditRecorder.class), java.time.Clock.fixed(now, java.time.ZoneOffset.UTC));
        UpdateProfessionalSessionRequest staleRequest = new UpdateProfessionalSessionRequest(SessionType.INDIVIDUAL,
                ActivityType.EDUCATIONAL_ACTIVITY, LocalDate.of(2026, 1, 2), LocalTime.of(10, 0), 45,
                null, null, "Stale topic", "Stale description", null, List.of(student.getId()), 1L);

        assertThatThrownBy(() -> service.update(actor, session.getId(), staleRequest))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getStatus()).isEqualTo(HttpStatus.CONFLICT);
        org.assertj.core.api.Assertions.assertThat(session.getTopic()).isEqualTo("Original topic");
        verify(participants, never()).deleteAllBySessionId(session.getId());
        verify(sessions).findForUpdateByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(session.getId(), specialistId);
    }

    private AuthenticatedUser actor(UUID specialistId) {
        return new AuthenticatedUser(specialistId, "specialist@example.org", "Specialist", "hash",
                md.eduincluziv.user.api.Role.PSYCHOLOGIST);
    }

    private Student student(UUID specialistId, Instant now) {
        return new Student("REG-" + UUID.randomUUID(), "Fictional", "Student", LocalDate.of(2014, 1, 1),
                StudentStatus.CES, null, specialistId, now);
    }
}
