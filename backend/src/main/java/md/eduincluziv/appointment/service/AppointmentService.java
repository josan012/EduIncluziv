package md.eduincluziv.appointment.service;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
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
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentAccessPolicy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_INTERVAL_DAYS = 90;

    private final AppointmentRepository appointments;
    private final RecurrenceRuleRepository recurrenceRules;
    private final StudentRepository students;
    private final StudentAccessPolicy accessPolicy;
    private final AppointmentValidationChain validationChain;
    private final AppointmentMapper mapper;
    private final InstitutionalCalendar calendar;
    private final AuditRecorder audit;
    private final Clock clock;

    public AppointmentService(AppointmentRepository appointments, RecurrenceRuleRepository recurrenceRules,
                              StudentRepository students, StudentAccessPolicy accessPolicy,
                              AppointmentValidationChain validationChain, AppointmentMapper mapper,
                              InstitutionalCalendar calendar, AuditRecorder audit, Clock clock) {
        this.appointments = appointments;
        this.recurrenceRules = recurrenceRules;
        this.students = students;
        this.accessPolicy = accessPolicy;
        this.validationChain = validationChain;
        this.mapper = mapper;
        this.calendar = calendar;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public AppointmentCreationResponse create(AuthenticatedUser actor, CreateAppointmentRequest request) {
        AppointmentDraft draft = new AppointmentDraft(request.studentId(), request.activityType(), request.title(),
                request.startsAt(), request.endsAt(), request.location(), request.observations(),
                request.recurrence() == null ? null : request.recurrence().endDate(), null);
        var validated = validationChain.validate(actor, draft);
        Student student = loadStudent(request.studentId());
        Instant now = clock.instant();
        RecurrenceRule rule = request.recurrence() == null ? null : recurrenceRules.save(new RecurrenceRule(
                request.startsAt().toLocalDate(), request.recurrence().endDate(), request.startsAt().toLocalTime(),
                Math.toIntExact(validated.durationSeconds()), calendar.zoneId().getId(), now));
        List<Appointment> rows = validated.occurrences().stream()
                .map(occurrence -> newAppointment(actor.id(), student, rule, occurrence, request, now))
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
    public AppointmentResponse get(AuthenticatedUser actor, UUID appointmentId) {
        accessPolicy.requireProfessional(actor);
        return appointments.findAccessibleById(appointmentId, actor.id()).map(mapper::toResponse)
                .orElseThrow(this::notFound);
    }

    @Transactional
    public AppointmentResponse update(AuthenticatedUser actor, UUID appointmentId,
                                      UpdateAppointmentRequest request) {
        accessPolicy.requireProfessional(actor);
        Appointment appointment = appointments.findAccessibleById(appointmentId, actor.id())
                .orElseThrow(this::notFound);
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_CANCELLED",
                    "A cancelled appointment cannot be changed.");
        }
        AppointmentDraft draft = new AppointmentDraft(request.studentId(), request.activityType(), request.title(),
                request.startsAt(), request.endsAt(), request.location(), request.observations(), null, appointmentId);
        var validated = validationChain.validate(actor, draft);
        Student student = loadStudent(request.studentId());
        Appointment locked = appointments.findForUpdate(appointmentId, actor.id()).orElseThrow(this::notFound);
        requireExpectedVersion(request.version(), locked.getVersion());
        AppointmentOccurrence occurrence = validated.occurrences().getFirst();
        if (locked.getRecurrenceRule() != null && appointments.existsByRecurrenceRule_IdAndOccurrenceLocalDateAndIdNot(
                locked.getRecurrenceRule().getId(), occurrence.localDate(), appointmentId)) {
            throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_CONFLICT",
                    "The recurrence series already contains an appointment on that local date.");
        }
        locked.updateDetails(student, locked.getRecurrenceRule() == null ? null : occurrence.localDate(),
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
    public void cancel(AuthenticatedUser actor, UUID appointmentId) {
        accessPolicy.requireProfessional(actor);
        Appointment appointment = appointments.findAccessibleById(appointmentId, actor.id())
                .orElseThrow(this::notFound);
        try {
            appointment.cancel(clock.instant());
            appointments.flush();
        } catch (IllegalStateException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "APPOINTMENT_CANCELLED", "The appointment is already cancelled.");
        }
        audit.record(actor.id(), "APPOINTMENT_CANCELLED", "APPOINTMENT", appointmentId, "SUCCEEDED");
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> interval(AuthenticatedUser actor, LocalDate fromDate, LocalDate toDate,
                                               boolean includeCancelled, int page, int size) {
        accessPolicy.requireProfessional(actor);
        validateQuery(fromDate, toDate, page, size);
        return query(actor, calendar.startOfDay(fromDate), calendar.startOfNextDay(toDate),
                includeCancelled, page, size);
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> daily(AuthenticatedUser actor, LocalDate date,
                                            boolean includeCancelled, int page, int size) {
        accessPolicy.requireProfessional(actor);
        if (date == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "A schedule date is required.");
        }
        validatePage(page, size);
        return query(actor, calendar.startOfDay(date), calendar.startOfNextDay(date), includeCancelled, page, size);
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> weekly(AuthenticatedUser actor, LocalDate weekOf,
                                             boolean includeCancelled, int page, int size) {
        accessPolicy.requireProfessional(actor);
        if (weekOf == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "A week reference date is required.");
        }
        validatePage(page, size);
        LocalDate monday = weekOf.with(java.time.DayOfWeek.MONDAY);
        return query(actor, calendar.startOfDay(monday), calendar.startOfDay(monday.plusWeeks(1)),
                includeCancelled, page, size);
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> upcoming(AuthenticatedUser actor, int days, int page, int size) {
        accessPolicy.requireProfessional(actor);
        validatePage(page, size);
        if (days < 1 || days > MAX_INTERVAL_DAYS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
                    "Upcoming appointment range must be between 1 and 90 days.");
        }
        Instant from = clock.instant();
        Instant to = calendar.startOfDay(from.atZone(calendar.zoneId()).toLocalDate().plusDays(days));
        return appointments.findUpcoming(actor.id(), from, to, pageRequest(page, size)).map(mapper::toResponse);
    }

    private Appointment newAppointment(UUID specialistId, Student student, RecurrenceRule rule,
                                       AppointmentOccurrence occurrence, CreateAppointmentRequest request, Instant now) {
        return new Appointment(specialistId, student, rule, rule == null ? null : occurrence.localDate(),
                request.activityType(), request.title(), occurrence.startsAt(), occurrence.endsAt(),
                calendar.zoneId().getId(), request.location(), request.observations(), now);
    }

    private Page<AppointmentResponse> query(AuthenticatedUser actor, Instant from, Instant to,
                                             boolean includeCancelled, int page, int size) {
        return appointments.findAccessibleInInterval(actor.id(), from, to, includeCancelled,
                pageRequest(page, size)).map(mapper::toResponse);
    }

    private PageRequest pageRequest(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "startsAt").and(Sort.by(Sort.Direction.ASC, "id")));
    }

    private Student loadStudent(UUID studentId) {
        if (studentId == null) {
            return null;
        }
        return students.findByIdAndArchivedAtIsNull(studentId).orElseThrow(this::notFound);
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
