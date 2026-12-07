package md.eduincluziv.session.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.session.domain.SessionType;
import md.eduincluziv.session.dto.ProfessionalSessionRequest;
import md.eduincluziv.session.dto.ProfessionalSessionResponse;
import md.eduincluziv.session.dto.SessionParticipantResponse;
import md.eduincluziv.session.dto.SessionStatisticsResponse;
import md.eduincluziv.session.dto.UpdateProfessionalSessionRequest;
import md.eduincluziv.session.entity.ProfessionalSession;
import md.eduincluziv.session.entity.SessionParticipant;
import md.eduincluziv.session.mapper.ProfessionalSessionMapper;
import md.eduincluziv.session.repository.ProfessionalSessionRepository;
import md.eduincluziv.session.repository.SessionParticipantReference;
import md.eduincluziv.session.repository.SessionParticipantRepository;
import md.eduincluziv.session.repository.SessionStatisticsAggregate;
import md.eduincluziv.session.validator.ProfessionalSessionValidator;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.user.domain.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfessionalSessionService {

    private final ProfessionalSessionRepository sessions;
    private final SessionParticipantRepository participants;
    private final StudentRepository students;
    private final StudentAccessPolicy accessPolicy;
    private final ProfessionalSessionValidator validator;
    private final ProfessionalSessionMapper mapper;
    private final AuditService audit;
    private final Clock clock;

    public ProfessionalSessionService(ProfessionalSessionRepository sessions,
                                     SessionParticipantRepository participants,
                                     StudentRepository students, StudentAccessPolicy accessPolicy,
                                     ProfessionalSessionValidator validator, ProfessionalSessionMapper mapper,
                                     AuditService audit, Clock clock) {
        this.sessions = sessions;
        this.participants = participants;
        this.students = students;
        this.accessPolicy = accessPolicy;
        this.validator = validator;
        this.mapper = mapper;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public ProfessionalSessionResponse create(AuthenticatedUser actor, ProfessionalSessionRequest request) {
        validateRequest(actor, request.sessionType(), request.durationMinutes(), request.participantIds());
        List<Student> authorizedStudents = loadAuthorizedStudents(request.participantIds());
        ProfessionalSession session = sessions.saveAndFlush(new ProfessionalSession(actor.id(), request.sessionType(),
                request.activityType(), request.sessionDate(), request.startTime(), request.durationMinutes(),
                request.subject(), request.teacherName(), request.topic(), request.description(),
                optionalText(request.professionalObservations()), clock.instant()));
        List<SessionParticipant> participantRows = authorizedStudents.stream()
                .map(student -> new SessionParticipant(session, student)).toList();
        participants.saveAllAndFlush(participantRows);
        audit.record(actor.id(), "PROFESSIONAL_SESSION_CREATED", "PROFESSIONAL_SESSION", session.getId(), "SUCCEEDED");
        return mapper.toResponse(session, authorizedStudents.stream().map(mapper::toParticipantResponse).toList());
    }

    @Transactional(readOnly = true)
    public ProfessionalSessionResponse get(AuthenticatedUser actor, UUID sessionId) {
        accessPolicy.requireProfessional(actor);
        ProfessionalSession session = sessions.findByIdAndArchivedAtIsNull(sessionId).orElseThrow(this::sessionNotFound);
        List<SessionParticipantReference> studentReferences = participants.findReferencesBySessionId(sessionId);
        List<UUID> studentIds = studentReferences.stream().map(SessionParticipantReference::studentId).toList();
        accessPolicy.requireSessionStudentScope(actor, studentIds, session.getResponsibleSpecialistId());
        return mapper.toResponse(session,
                studentReferences.stream().map(mapper::toParticipantResponse).toList());
    }

    @Transactional
    public ProfessionalSessionResponse update(AuthenticatedUser actor, UUID sessionId,
                                               UpdateProfessionalSessionRequest request) {
        accessPolicy.requireProfessional(actor);
        getOwnedSession(actor, sessionId);
        accessPolicy.requireSessionStudentScope(actor, participants.findStudentIdsBySessionId(sessionId), actor.id());
        validateRequest(actor, request.sessionType(), request.durationMinutes(), request.participantIds());
        List<Student> authorizedStudents = loadAuthorizedStudents(request.participantIds());
        ProfessionalSession session = sessions.findForUpdateByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(
                        sessionId, actor.id())
                .orElseThrow(this::sessionNotFound);
        requireExpectedVersion(request.version(), session.getVersion());
        session.updateDetails(request.sessionType(), request.activityType(), request.sessionDate(), request.startTime(),
                request.durationMinutes(), request.subject(), request.teacherName(), request.topic(),
                request.description(), optionalText(request.professionalObservations()), clock.instant());
        participants.deleteAllBySessionId(sessionId);
        participants.flush();
        participants.saveAllAndFlush(authorizedStudents.stream()
                .map(student -> new SessionParticipant(session, student)).toList());
        sessions.flush();
        audit.record(actor.id(), "PROFESSIONAL_SESSION_UPDATED", "PROFESSIONAL_SESSION", sessionId, "SUCCEEDED");
        return mapper.toResponse(session, authorizedStudents.stream().map(mapper::toParticipantResponse).toList());
    }

    @Transactional(readOnly = true)
    public Page<ProfessionalSessionResponse> findOwned(AuthenticatedUser actor, LocalDate fromDate,
                                                        LocalDate toDate, md.eduincluziv.session.domain.ActivityType activityType,
                                                        int page, int size) {
        Role role = accessPolicy.requireProfessional(actor);
        validateFilters(fromDate, toDate, page, size);
        Page<ProfessionalSession> result = sessions.findOwnedSessions(actor.id(), fromDate, toDate, activityType,
                role == Role.PSYCHOLOGIST,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "sessionDate")
                        .and(Sort.by(Sort.Direction.DESC, "startTime"))));
        return mapPage(result);
    }

    @Transactional(readOnly = true)
    public Page<ProfessionalSessionResponse> findStudentHistory(AuthenticatedUser actor, UUID studentId,
                                                                 int page, int size) {
        accessPolicy.requireStudentAssignment(actor, studentId);
        validateFilters(null, null, page, size);
        Page<ProfessionalSession> result = sessions.findAccessibleHistoryForStudent(actor.id(), studentId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "sessionDate")
                        .and(Sort.by(Sort.Direction.DESC, "startTime"))));
        return mapPage(result);
    }

    @Transactional
    public void archive(AuthenticatedUser actor, UUID sessionId) {
        accessPolicy.requireProfessional(actor);
        ProfessionalSession session = getOwnedSession(actor, sessionId);
        accessPolicy.requireSessionStudentScope(actor, participants.findStudentIdsBySessionId(sessionId), actor.id());
        try {
            session.archive(actor.id(), clock.instant());
        } catch (IllegalStateException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_ARCHIVED", "Archived sessions cannot be changed.");
        }
        audit.record(actor.id(), "PROFESSIONAL_SESSION_ARCHIVED", "PROFESSIONAL_SESSION", sessionId, "SUCCEEDED");
    }

    @Transactional(readOnly = true)
    public SessionStatisticsResponse statistics(AuthenticatedUser actor, LocalDate fromDate,
                                                 LocalDate toDate, md.eduincluziv.session.domain.ActivityType activityType) {
        Role role = accessPolicy.requireProfessional(actor);
        validateDateRange(fromDate, toDate);
        SessionStatisticsAggregate values = sessions.calculateStatistics(actor.id(), fromDate, toDate, activityType,
                role == Role.PSYCHOLOGIST,
                SessionType.INDIVIDUAL, SessionType.GROUP);
        long sessionCount = number(values.numberOfSessions());
        long individualCount = number(values.numberOfIndividualSessions());
        long groupCount = number(values.numberOfGroupSessions());
        long uniqueParticipants = number(values.numberOfUniqueParticipants());
        long associations = number(values.totalParticipantSessionAssociations());
        BigDecimal average = uniqueParticipants == 0 ? BigDecimal.ZERO.setScale(2)
                : BigDecimal.valueOf(associations).divide(BigDecimal.valueOf(uniqueParticipants), 2, RoundingMode.HALF_UP);
        return new SessionStatisticsResponse(sessionCount, individualCount, groupCount,
                uniqueParticipants, associations, average);
    }

    private void validateRequest(AuthenticatedUser actor, SessionType sessionType,
                                 int durationMinutes, List<UUID> participantIds) {
        validator.validate(sessionType, durationMinutes, participantIds);
        accessPolicy.requireSessionStudentScope(actor, participantIds, null);
    }

    private List<Student> loadAuthorizedStudents(List<UUID> studentIds) {
        List<Student> result = students.findAllById(studentIds);
        if (result.size() != studentIds.size() || result.stream().anyMatch(student -> student.getArchivedAt() != null)) {
            throw studentNotFound();
        }
        return result;
    }

    private ProfessionalSession getOwnedSession(AuthenticatedUser actor, UUID sessionId) {
        return sessions.findByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(sessionId, actor.id())
                .orElseThrow(this::sessionNotFound);
    }

    private Page<ProfessionalSessionResponse> mapPage(Page<ProfessionalSession> page) {
        List<UUID> sessionIds = page.getContent().stream().map(ProfessionalSession::getId).toList();
        Map<UUID, List<SessionParticipantResponse>> participantsBySession = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            for (SessionParticipantReference reference : participants.findReferencesBySessionIds(sessionIds)) {
                participantsBySession.computeIfAbsent(reference.sessionId(), ignored -> new ArrayList<>())
                        .add(mapper.toParticipantResponse(reference));
            }
        }
        return page.map(session -> mapper.toResponse(session,
                participantsBySession.getOrDefault(session.getId(), List.of())));
    }

    private void validateFilters(LocalDate fromDate, LocalDate toDate, int page, int size) {
        validateDateRange(fromDate, toDate);
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        }
    }

    private void validateDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "The date range is invalid.");
        }
    }

    private long number(Number value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private void requireExpectedVersion(Long expectedVersion, long currentVersion) {
        if (expectedVersion == null || expectedVersion != currentVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "CONCURRENT_UPDATE",
                    "The session changed after it was loaded. Reload and retry.");
        }
    }

    private String optionalText(String value) {
        return value == null ? "" : value;
    }

    private ApiException studentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "The requested student was not found.");
    }

    private ApiException sessionNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "The requested session was not found.");
    }

}
