package md.eduincluziv.session.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.session.api.SessionReportStatisticsQuery;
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
import md.eduincluziv.session.repository.ReportSessionCount;
import md.eduincluziv.session.repository.SessionStatisticsAggregate;
import md.eduincluziv.session.validator.ProfessionalSessionValidator;
import md.eduincluziv.student.api.StudentAccessQuery;
import md.eduincluziv.student.api.StudentAccessSummary;
import md.eduincluziv.user.api.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfessionalSessionService implements SessionReportStatisticsQuery {

    private static final int CANDIDATE_BATCH_SIZE = 100;

    private final ProfessionalSessionRepository sessions;
    private final SessionParticipantRepository participants;
    private final StudentAccessQuery students;
    private final ProfessionalSessionValidator validator;
    private final ProfessionalSessionMapper mapper;
    private final AuditRecorder audit;
    private final Clock clock;

    public ProfessionalSessionService(ProfessionalSessionRepository sessions,
                                     SessionParticipantRepository participants,
                                     StudentAccessQuery students, ProfessionalSessionValidator validator,
                                     ProfessionalSessionMapper mapper, AuditRecorder audit, Clock clock) {
        this.sessions = sessions;
        this.participants = participants;
        this.students = students;
        this.validator = validator;
        this.mapper = mapper;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public ProfessionalSessionResponse create(ActorIdentity actor, ProfessionalSessionRequest request) {
        validateRequest(actor, request.sessionType(), request.durationMinutes(), request.participantIds());
        List<StudentAccessSummary> authorizedStudents = students.findActiveSessionStudentsForWrite(
                actor, request.participantIds());
        ProfessionalSession session = sessions.saveAndFlush(new ProfessionalSession(actor.id(), request.sessionType(),
                request.activityType(), request.sessionDate(), request.startTime(), request.durationMinutes(),
                request.subject(), request.teacherName(), request.topic(), request.description(),
                optionalText(request.professionalObservations()), clock.instant()));
        participants.saveAllAndFlush(authorizedStudents.stream()
                .map(student -> new SessionParticipant(session, student.id())).toList());
        audit.record(actor.id(), "PROFESSIONAL_SESSION_CREATED", "PROFESSIONAL_SESSION", session.getId(), "SUCCEEDED");
        return mapper.toResponse(session, authorizedStudents.stream().map(mapper::toParticipantResponse).toList());
    }

    @Transactional(readOnly = true)
    public ProfessionalSessionResponse get(ActorIdentity actor, UUID sessionId) {
        students.requireProfessional(actor);
        ProfessionalSession session = sessions.findByIdAndArchivedAtIsNull(sessionId).orElseThrow(this::sessionNotFound);
        List<UUID> studentIds = participants.findStudentIdsBySessionId(sessionId);
        students.requireSessionStudentScope(actor, studentIds, session.getResponsibleSpecialistId());
        List<StudentAccessSummary> summaries = students.findSessionParticipantSummaries(
                actor, studentIds, session.getResponsibleSpecialistId());
        return mapper.toResponse(session, summaries.stream().map(mapper::toParticipantResponse).toList());
    }

    @Transactional
    public ProfessionalSessionResponse update(ActorIdentity actor, UUID sessionId,
                                               UpdateProfessionalSessionRequest request) {
        students.requireProfessional(actor);
        getOwnedSession(actor, sessionId);
        students.requireSessionStudentScopeForMutation(actor,
                participants.findStudentIdsBySessionId(sessionId), actor.id());
        validateRequest(actor, request.sessionType(), request.durationMinutes(), request.participantIds());
        List<StudentAccessSummary> authorizedStudents = students.findActiveSessionStudentsForWrite(
                actor, request.participantIds());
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
                .map(student -> new SessionParticipant(session, student.id())).toList());
        sessions.flush();
        audit.record(actor.id(), "PROFESSIONAL_SESSION_UPDATED", "PROFESSIONAL_SESSION", sessionId, "SUCCEEDED");
        return mapper.toResponse(session, authorizedStudents.stream().map(mapper::toParticipantResponse).toList());
    }

    @Transactional(readOnly = true)
    public Page<ProfessionalSessionResponse> findOwned(ActorIdentity actor, LocalDate fromDate,
                                                        LocalDate toDate, md.eduincluziv.session.domain.ActivityType activityType,
                                                        int page, int size) {
        Role role = students.requireProfessional(actor);
        validateFilters(fromDate, toDate, page, size);
        boolean includeUnassigned = role == Role.PSYCHOLOGIST;
        Sort sort = sessionSort();
        Function<Pageable, Page<ProfessionalSession>> query = pageable ->
                sessions.findOwnedCandidates(actor.id(), fromDate, toDate, activityType, pageable);
        Page<ProfessionalSession> result = findAuthorizedSessionPage(actor, page, size, sort, query,
                includeUnassigned);
        return mapPage(result, actor, includeUnassigned);
    }

    @Transactional(readOnly = true)
    public Page<ProfessionalSessionResponse> findStudentHistory(ActorIdentity actor, UUID studentId,
                                                                 int page, int size) {
        students.requireAssignedStudent(actor, studentId);
        validateFilters(null, null, page, size);
        Sort sort = sessionSort();
        Function<Pageable, Page<ProfessionalSession>> query = pageable ->
                sessions.findHistoryCandidatesForStudent(studentId, pageable);
        Page<ProfessionalSession> result = findAuthorizedSessionPage(actor, page, size, sort, query, false);
        return mapPage(result, actor, false);
    }

    @Transactional
    public void archive(ActorIdentity actor, UUID sessionId) {
        students.requireProfessional(actor);
        ProfessionalSession session = getOwnedSession(actor, sessionId);
        students.requireSessionStudentScopeForMutation(actor,
                participants.findStudentIdsBySessionId(sessionId), actor.id());
        try {
            session.archive(actor.id(), clock.instant());
        } catch (IllegalStateException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_ARCHIVED", "Archived sessions cannot be changed.");
        }
        audit.record(actor.id(), "PROFESSIONAL_SESSION_ARCHIVED", "PROFESSIONAL_SESSION", sessionId, "SUCCEEDED");
    }

    @Transactional(readOnly = true)
    public SessionStatisticsResponse statistics(ActorIdentity actor, LocalDate fromDate,
                                                 LocalDate toDate, md.eduincluziv.session.domain.ActivityType activityType) {
        Role role = students.requireProfessional(actor);
        validateDateRange(fromDate, toDate);
        SessionStatisticsAggregate values = calculateStatistics(actor, fromDate, toDate,
                activityType, role == Role.PSYCHOLOGIST);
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

    @Override
    @Transactional(readOnly = true)
    public long countReportableByStudentAndPeriod(ActorIdentity actor, UUID studentId,
                                                   LocalDate fromDate, LocalDate toDate) {
        students.requireAssignedStudent(actor, studentId);
        long count = 0;
        int candidatePage = 0;
        Page<ProfessionalSession> candidates;
        Sort sort = Sort.by(Sort.Direction.DESC, "sessionDate")
                .and(Sort.by(Sort.Direction.DESC, "startTime"))
                .and(Sort.by(Sort.Direction.DESC, "id"));
        do {
            candidates = sessions.findReportableCandidatesForStudent(studentId, fromDate, toDate,
                    PageRequest.of(candidatePage, CANDIDATE_BATCH_SIZE, sort));
            Map<UUID, List<UUID>> bySession = participantIdsBySession(candidates.getContent());
            for (ProfessionalSession session : candidates.getContent()) {
                if (students.areAllAssignmentsActive(actor,
                        bySession.getOrDefault(session.getId(), List.of()))) {
                    count++;
                }
            }
            candidatePage++;
        } while (candidates.hasNext());
        return count;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Long> countForStudentsAndPeriod(ActorIdentity actor, List<UUID> studentIds,
                                                     LocalDate fromDate, LocalDate toDate) {
        students.requireProfessional(actor);
        if (studentIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> counts = new HashMap<>();
        for (ReportSessionCount count : sessions.countForStudentsAndPeriod(studentIds, fromDate, toDate)) {
            counts.put(count.studentId(), count.count());
        }
        return Map.copyOf(counts);
    }

    private Page<ProfessionalSession> findAuthorizedSessionPage(
            ActorIdentity actor, int page, int size, Sort sort,
            Function<Pageable, Page<ProfessionalSession>> candidateQuery, boolean includeUnassigned) {
        long selectedFrom = (long) page * size;
        long selectedTo = selectedFrom + size;
        long authorizedCount = 0;
        List<ProfessionalSession> selected = new ArrayList<>(size);
        int candidatePage = 0;
        Page<ProfessionalSession> candidates;
        do {
            candidates = candidateQuery.apply(PageRequest.of(candidatePage, CANDIDATE_BATCH_SIZE, sort));
            Map<UUID, List<UUID>> bySession = participantIdsBySession(candidates.getContent());
            for (ProfessionalSession candidate : candidates.getContent()) {
                List<UUID> participantIds = bySession.getOrDefault(candidate.getId(), List.of());
                if (includeUnassigned || participantIds.isEmpty()
                        || students.areAllAssignmentsActive(actor, participantIds)) {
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

    private SessionStatisticsAggregate calculateStatistics(ActorIdentity actor, LocalDate fromDate,
                                                            LocalDate toDate,
                                                            md.eduincluziv.session.domain.ActivityType activityType,
                                                            boolean includeUnassigned) {
        long totalSessions = 0;
        long individualSessions = 0;
        long groupSessions = 0;
        long associations = 0;
        Sort sort = sessionSort();
        int page = 0;
        Page<ProfessionalSession> candidatePage;
        do {
            candidatePage = sessions.findOwnedCandidates(actor.id(), fromDate, toDate, activityType,
                    PageRequest.of(page, CANDIDATE_BATCH_SIZE, sort));
            Map<UUID, List<UUID>> bySession = participantIdsBySession(candidatePage.getContent());
            for (ProfessionalSession candidate : candidatePage.getContent()) {
                List<UUID> participantIds = bySession.getOrDefault(candidate.getId(), List.of());
                if (includeUnassigned || participantIds.isEmpty()
                        || students.areAllAssignmentsActive(actor, participantIds)) {
                    totalSessions++;
                    if (candidate.getSessionType() == SessionType.INDIVIDUAL) {
                        individualSessions++;
                    } else if (candidate.getSessionType() == SessionType.GROUP) {
                        groupSessions++;
                    }
                    associations += participantIds.size();
                }
            }
            page++;
        } while (candidatePage.hasNext());
        long uniqueParticipants = countUniqueParticipants(actor, fromDate, toDate, activityType, includeUnassigned);
        return new SessionStatisticsAggregate(totalSessions, individualSessions, groupSessions,
                uniqueParticipants, associations);
    }

    private long countUniqueParticipants(ActorIdentity actor, LocalDate fromDate, LocalDate toDate,
                                         md.eduincluziv.session.domain.ActivityType activityType,
                                         boolean includeUnassigned) {
        long total = 0;
        int studentPage = 0;
        Page<UUID> candidateStudentIds;
        Sort byStudentId = Sort.by(Sort.Direction.ASC, "studentId");
        Sort bySession = sessionSort();
        do {
            candidateStudentIds = participants.findDistinctOwnedParticipantIds(actor.id(), fromDate, toDate,
                    activityType, PageRequest.of(studentPage, CANDIDATE_BATCH_SIZE, byStudentId));
            List<UUID> studentBatch = candidateStudentIds.getContent();
            if (includeUnassigned) {
                total += studentBatch.size();
            } else if (!studentBatch.isEmpty()) {
                Set<UUID> batchIds = Set.copyOf(studentBatch);
                Set<UUID> inAuthorizedSession = new HashSet<>();
                int sessionPage = 0;
                Page<ProfessionalSession> candidateSessions;
                do {
                    candidateSessions = sessions.findOwnedCandidatesForParticipantIds(actor.id(), fromDate, toDate,
                            activityType, studentBatch, PageRequest.of(sessionPage, CANDIDATE_BATCH_SIZE, bySession));
                    Map<UUID, List<UUID>> participantsInPage = participantIdsBySession(candidateSessions.getContent());
                    for (ProfessionalSession session : candidateSessions.getContent()) {
                        List<UUID> ids = participantsInPage.getOrDefault(session.getId(), List.of());
                        if (students.areAllAssignmentsActive(actor, ids)) {
                            ids.stream().filter(batchIds::contains).forEach(inAuthorizedSession::add);
                        }
                    }
                    sessionPage++;
                } while (candidateSessions.hasNext());
                total += inAuthorizedSession.size();
            }
            studentPage++;
        } while (candidateStudentIds.hasNext());
        return total;
    }

    private Map<UUID, List<UUID>> participantIdsBySession(List<ProfessionalSession> sessionRows) {
        Map<UUID, List<UUID>> bySession = new HashMap<>();
        if (sessionRows.isEmpty()) {
            return bySession;
        }
        List<UUID> sessionIds = sessionRows.stream().map(ProfessionalSession::getId).toList();
        for (SessionParticipantReference reference : participants.findReferencesBySessionIds(sessionIds)) {
            bySession.computeIfAbsent(reference.sessionId(), ignored -> new ArrayList<>()).add(reference.studentId());
        }
        return bySession;
    }

    private Page<ProfessionalSessionResponse> mapPage(Page<ProfessionalSession> page,
                                                       ActorIdentity actor, boolean allowUnassigned) {
        List<UUID> sessionIds = page.getContent().stream().map(ProfessionalSession::getId).toList();
        Map<UUID, List<UUID>> participantIdsBySession = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            for (SessionParticipantReference reference : participants.findReferencesBySessionIds(sessionIds)) {
                participantIdsBySession.computeIfAbsent(reference.sessionId(), ignored -> new ArrayList<>())
                        .add(reference.studentId());
            }
        }
        List<UUID> allStudentIds = participantIdsBySession.values().stream().flatMap(List::stream).distinct().toList();
        List<StudentAccessSummary> summaries = allStudentIds.isEmpty() ? List.of()
                : allowUnassigned
                ? students.findSessionParticipantSummaries(actor, allStudentIds, actor.id())
                : students.findAssignedSummaries(actor, allStudentIds);
        Map<UUID, StudentAccessSummary> summaryById = new HashMap<>();
        summaries.forEach(summary -> summaryById.put(summary.id(), summary));
        Map<UUID, List<SessionParticipantResponse>> responseParticipants = new HashMap<>();
        participantIdsBySession.forEach((sessionId, ids) -> responseParticipants.put(sessionId,
                ids.stream().map(summaryById::get).filter(java.util.Objects::nonNull)
                        .map(mapper::toParticipantResponse).toList()));
        return page.map(session -> mapper.toResponse(session,
                responseParticipants.getOrDefault(session.getId(), List.of())));
    }

    private ProfessionalSession getOwnedSession(ActorIdentity actor, UUID sessionId) {
        return sessions.findByIdAndResponsibleSpecialistIdAndArchivedAtIsNull(sessionId, actor.id())
                .orElseThrow(this::sessionNotFound);
    }

    private void validateRequest(ActorIdentity actor, SessionType sessionType,
                                 int durationMinutes, List<UUID> participantIds) {
        validator.validate(sessionType, durationMinutes, participantIds);
        students.requireSessionStudentScope(actor, participantIds, null);
    }

    private Sort sessionSort() {
        return Sort.by(Sort.Direction.DESC, "sessionDate")
                .and(Sort.by(Sort.Direction.DESC, "startTime"))
                .and(Sort.by(Sort.Direction.DESC, "id"));
    }

    private void validateFilters(LocalDate fromDate, LocalDate toDate, int page, int size) {
        validateDateRange(fromDate, toDate);
        if (page < 0 || size < 1 || size > CANDIDATE_BATCH_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        }
    }

    private void validateDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "The date range is invalid.");
        }
    }

    private long number(Number value) {
        return value == null ? 0 : value.longValue();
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

    private ApiException sessionNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "The requested session was not found.");
    }
}
