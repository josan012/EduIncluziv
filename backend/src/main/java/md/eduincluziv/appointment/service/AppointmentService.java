package md.eduincluziv.appointment.service;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import md.eduincluziv.appointment.api.UpcomingAppointmentQuery;
import md.eduincluziv.appointment.api.UpcomingAppointmentSummary;
import md.eduincluziv.appointment.config.InstitutionalCalendar;
import md.eduincluziv.appointment.domain.AppointmentDraft;
import md.eduincluziv.appointment.domain.AppointmentOccurrence;
import md.eduincluziv.appointment.domain.AppointmentStatus;
import md.eduincluziv.appointment.dto.AppointmentCreationResponse;
import md.eduincluziv.appointment.dto.AppointmentResponse;
import md.eduincluziv.appointment.dto.CreateAppointmentRequest;
import md.eduincluziv.appointment.dto.UpdateAppointmentRequest;
import md.eduincluziv.appointment.entity.Appointment;
import md.eduincluziv.appointment.entity.RecurrenceRule;
import md.eduincluziv.appointment.mapper.AppointmentMapper;
import md.eduincluziv.appointment.repository.AppointmentRepository;
import md.eduincluziv.appointment.repository.RecurrenceRuleRepository;
import md.eduincluziv.appointment.validator.AppointmentValidationChain;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.student.api.StudentAccessQuery;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentService implements UpcomingAppointmentQuery {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_INTERVAL_DAYS = 90;
    private static final int AUTHORIZATION_CANDIDATE_BATCH = 100;

    private final AppointmentRepository appointments;
    private final RecurrenceRuleRepository recurrenceRules;
    private final StudentAccessQuery students;
    private final AppointmentValidationChain validationChain;
    private final AppointmentMapper mapper;
    private final InstitutionalCalendar calendar;
    private final AuditRecorder audit;
    private final Clock clock;

    public AppointmentService(AppointmentRepository appointments, RecurrenceRuleRepository recurrenceRules,
                              StudentAccessQuery students, AppointmentValidationChain validationChain,
                              AppointmentMapper mapper, InstitutionalCalendar calendar,
                              AuditRecorder audit, Clock clock) {
        this.appointments = appointments;
        this.recurrenceRules = recurrenceRules;
        this.students = students;
        this.validationChain = validationChain;
        this.mapper = mapper;
        this.calendar = calendar;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public AppointmentCreationResponse create(ActorIdentity actor, CreateAppointmentRequest request) {
        AppointmentDraft draft = new AppointmentDraft(request.studentId(), request.activityType(), request.title(),
                request.startsAt(), request.endsAt(), request.location(), request.observations(),
                request.recurrence() == null ? null : request.recurrence().endDate(), null);
        var validated = validationChain.validate(actor, draft);
        UUID studentId = loadActiveStudentId(actor, request.studentId());
        Instant now = clock.instant();
        RecurrenceRule rule = request.recurrence() == null ? null : recurrenceRules.save(new RecurrenceRule(
                request.startsAt().toLocalDate(), request.recurrence().endDate(), request.startsAt().toLocalTime(),
                Math.toIntExact(validated.durationSeconds()), calendar.zoneId().getId(), now));
        List<Appointment> rows = validated.occurrences().stream()
                .map(occurrence -> newAppointment(actor.id(), studentId, rule, occurrence, request, now))
                .toList();
        try {
            List<Appointment> saved = appointments.saveAllAndFlush(rows);
            audit.record(actor.id(), "APPOINTMENT_CREATED", "APPOINTMENT", saved.getFirst().getId(), "SUCCEEDED");
            return new AppointmentCreationResponse(mapper.toResponse(saved.getFirst()),
                    rule == null ? null : rule.getId(), saved.size());
        } catch (DataIntegrityViolationException exception) {
            if (isExclusionViolation(exception)) {
                throw conflict();
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public AppointmentResponse get(ActorIdentity actor, UUID appointmentId) {
        students.requireProfessional(actor);
        Appointment appointment = appointments.findByIdAndResponsibleSpecialistId(appointmentId, actor.id())
                .orElseThrow(this::notFound);
        requireAssignedIfStudent(actor, appointment.getStudentId());
        return mapper.toResponse(appointment);
    }

    @Transactional
    public AppointmentResponse update(ActorIdentity actor, UUID appointmentId, UpdateAppointmentRequest request) {
        students.requireProfessional(actor);
        Appointment current = appointments.findByIdAndResponsibleSpecialistId(appointmentId, actor.id())
                .orElseThrow(this::notFound);
        requireAssignedForMutationIfStudent(actor, current.getStudentId());
        if (current.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_CANCELLED",
                    "A cancelled appointment cannot be changed.");
        }
        AppointmentDraft draft = new AppointmentDraft(request.studentId(), request.activityType(), request.title(),
                request.startsAt(), request.endsAt(), request.location(), request.observations(), null, appointmentId);
        var validated = validationChain.validate(actor, draft);
        UUID studentId = loadActiveStudentId(actor, request.studentId());
        Appointment locked = appointments.findForUpdate(appointmentId, actor.id()).orElseThrow(this::notFound);
        requireExpectedVersion(request.version(), locked.getVersion());
        AppointmentOccurrence occurrence = validated.occurrences().getFirst();
        if (locked.getRecurrenceRule() != null && appointments.existsByRecurrenceRule_IdAndOccurrenceLocalDateAndIdNot(
                locked.getRecurrenceRule().getId(), occurrence.localDate(), appointmentId)) {
            throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_CONFLICT",
                    "The recurrence series already contains an appointment on that local date.");
        }
        locked.updateDetails(studentId, locked.getRecurrenceRule() == null ? null : occurrence.localDate(),
                request.activityType(), request.title(), occurrence.startsAt(), occurrence.endsAt(),
                calendar.zoneId().getId(), request.location(), request.observations(), clock.instant());
        try {
            appointments.flush();
        } catch (DataIntegrityViolationException exception) {
            if (isExclusionViolation(exception)) {
                throw conflict();
            }
            throw exception;
        }
        audit.record(actor.id(), "APPOINTMENT_UPDATED", "APPOINTMENT", appointmentId, "SUCCEEDED");
        return mapper.toResponse(locked);
    }

    @Transactional
    public void cancel(ActorIdentity actor, UUID appointmentId) {
        students.requireProfessional(actor);
        Appointment appointment = appointments.findByIdAndResponsibleSpecialistId(appointmentId, actor.id())
                .orElseThrow(this::notFound);
        requireAssignedForMutationIfStudent(actor, appointment.getStudentId());
        try {
            appointment.cancel(clock.instant());
            appointments.flush();
        } catch (IllegalStateException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_CANCELLED", "The appointment is already cancelled.");
        }
        audit.record(actor.id(), "APPOINTMENT_CANCELLED", "APPOINTMENT", appointmentId, "SUCCEEDED");
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> interval(ActorIdentity actor, LocalDate fromDate, LocalDate toDate,
                                               boolean includeCancelled, int page, int size) {
        students.requireProfessional(actor);
        validateQuery(fromDate, toDate, page, size);
        return query(actor, calendar.startOfDay(fromDate), calendar.startOfNextDay(toDate),
                includeCancelled, page, size, false);
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> daily(ActorIdentity actor, LocalDate date,
                                            boolean includeCancelled, int page, int size) {
        students.requireProfessional(actor);
        if (date == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "A schedule date is required.");
        }
        validatePage(page, size);
        return query(actor, calendar.startOfDay(date), calendar.startOfNextDay(date), includeCancelled, page, size, false);
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> weekly(ActorIdentity actor, LocalDate weekOf,
                                             boolean includeCancelled, int page, int size) {
        students.requireProfessional(actor);
        if (weekOf == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "A week reference date is required.");
        }
        validatePage(page, size);
        LocalDate monday = weekOf.with(java.time.DayOfWeek.MONDAY);
        return query(actor, calendar.startOfDay(monday), calendar.startOfDay(monday.plusWeeks(1)),
                includeCancelled, page, size, false);
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> upcoming(ActorIdentity actor, int days, int page, int size) {
        students.requireProfessional(actor);
        validatePage(page, size);
        if (days < 1 || days > MAX_INTERVAL_DAYS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
                    "Upcoming appointment range must be between 1 and 90 days.");
        }
        Instant from = clock.instant();
        Instant to = calendar.startOfDay(from.atZone(calendar.zoneId()).toLocalDate().plusDays(days));
        return query(actor, from, to, false, page, size, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UpcomingAppointmentSummary> findUpcomingFor(ActorIdentity actor, Instant fromInstant, int limit) {
        students.requireProfessional(actor);
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("The upcoming appointment limit must be between 1 and 100.");
        }
        Sort sort = appointmentSort(false);
        List<UpcomingAppointmentSummary> result = new ArrayList<>(limit);
        int candidatePage = 0;
        Page<Appointment> candidates;
        do {
            candidates = appointments.findUpcomingCandidatesFrom(actor.id(), fromInstant,
                    PageRequest.of(candidatePage, AUTHORIZATION_CANDIDATE_BATCH, sort));
            Set<UUID> assigned = assignedIdsFor(candidates.getContent(), actor);
            for (Appointment candidate : candidates.getContent()) {
                if (candidate.getStudentId() == null || assigned.contains(candidate.getStudentId())) {
                    result.add(new UpcomingAppointmentSummary(candidate.getId(), candidate.getTitle(),
                            candidate.getActivityType().name(), candidate.getStartsAt(), candidate.getEndsAt(),
                            candidate.getTimeZoneId(), candidate.getLocation()));
                    if (result.size() == limit) {
                        return List.copyOf(result);
                    }
                }
            }
            candidatePage++;
        } while (candidates.hasNext());
        return List.copyOf(result);
    }

    private Appointment newAppointment(UUID specialistId, UUID studentId, RecurrenceRule rule,
                                       AppointmentOccurrence occurrence, CreateAppointmentRequest request, Instant now) {
        return new Appointment(specialistId, studentId, rule, rule == null ? null : occurrence.localDate(),
                request.activityType(), request.title(), occurrence.startsAt(), occurrence.endsAt(),
                calendar.zoneId().getId(), request.location(), request.observations(), now);
    }

    private Page<AppointmentResponse> query(ActorIdentity actor, Instant from, Instant to,
                                             boolean includeCancelled, int page, int size, boolean upcomingOnly) {
        Sort sort = appointmentSort(false);
        Function<Pageable, Page<Appointment>> candidateQuery = upcomingOnly
                ? pageable -> appointments.findUpcomingCandidates(actor.id(), from, to, pageable)
                : pageable -> appointments.findIntervalCandidates(actor.id(), from, to, includeCancelled, pageable);
        return findAuthorizedPage(actor, page, size, sort, candidateQuery).map(mapper::toResponse);
    }

    private Page<Appointment> findAuthorizedPage(ActorIdentity actor, int page, int size, Sort sort,
                                                  Function<Pageable, Page<Appointment>> candidateQuery) {
        long selectedFrom = (long) page * size;
        long selectedTo = selectedFrom + size;
        long authorizedCount = 0;
        List<Appointment> selected = new ArrayList<>(size);
        int candidatePage = 0;
        Page<Appointment> candidates;
        do {
            candidates = candidateQuery.apply(PageRequest.of(candidatePage, AUTHORIZATION_CANDIDATE_BATCH, sort));
            Set<UUID> assigned = assignedIdsFor(candidates.getContent(), actor);
            for (Appointment candidate : candidates.getContent()) {
                if (candidate.getStudentId() == null || assigned.contains(candidate.getStudentId())) {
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

    private Set<UUID> assignedIdsFor(List<Appointment> appointments, ActorIdentity actor) {
        List<UUID> studentIds = appointments.stream().map(Appointment::getStudentId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        return studentIds.isEmpty() ? Set.of() : students.findAssignedStudentIds(actor, studentIds);
    }

    private Sort appointmentSort(boolean descending) {
        return Sort.by(descending ? Sort.Direction.DESC : Sort.Direction.ASC, "startsAt")
                .and(Sort.by(descending ? Sort.Direction.DESC : Sort.Direction.ASC, "id"));
    }

    private void requireAssignedIfStudent(ActorIdentity actor, UUID studentId) {
        if (studentId != null) {
            students.requireAssignedStudent(actor, studentId);
        }
    }

    private void requireAssignedForMutationIfStudent(ActorIdentity actor, UUID studentId) {
        if (studentId != null) {
            students.requireAssignedStudentForMutation(actor, studentId);
        }
    }

    private UUID loadActiveStudentId(ActorIdentity actor, UUID studentId) {
        if (studentId == null) {
            return null;
        }
        return students.findActiveAssignedStudentForMutation(actor, studentId)
                .map(md.eduincluziv.student.api.StudentAccessSummary::id).orElseThrow(this::notFound);
    }

    private void validateQuery(LocalDate fromDate, LocalDate toDate, int page, int size) {
        validatePage(page, size);
        if (fromDate == null || toDate == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "Both interval dates are required.");
        }
        long span = ChronoUnit.DAYS.between(fromDate, toDate);
        if (span < 0 || span >= MAX_INTERVAL_DAYS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
                    "Appointment date intervals must be ordered and no longer than 90 days.");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        }
    }

    private void requireExpectedVersion(Long expectedVersion, long currentVersion) {
        if (expectedVersion == null || expectedVersion != currentVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "CONCURRENT_UPDATE",
                    "The appointment changed after it was loaded. Reload and retry.");
        }
    }

    private boolean isExclusionViolation(Throwable exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof SQLException sqlException && "23P01".equals(sqlException.getSQLState())) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private ApiException conflict() {
        return new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_CONFLICT",
                "The requested appointment conflicts with the specialist's schedule.");
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "The requested appointment was not found.");
    }
}
