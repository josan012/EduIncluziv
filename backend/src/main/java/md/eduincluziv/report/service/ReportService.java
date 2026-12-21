package md.eduincluziv.report.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.document.infrastructure.DocumentStorage;
import md.eduincluziv.report.domain.ReportDataContext;
import md.eduincluziv.report.domain.ReportInterval;
import md.eduincluziv.report.domain.ReportOutputCatalog;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportPeriodStrategyRegistry;
import md.eduincluziv.report.domain.ReportStatus;
import md.eduincluziv.report.domain.ReportStudentIdentity;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.dto.CreateReportRequest;
import md.eduincluziv.report.dto.ReportArtifact;
import md.eduincluziv.report.dto.ReportMetadataResponse;
import md.eduincluziv.report.dto.ReportStudentOptionResponse;
import md.eduincluziv.report.entity.ReportRecord;
import md.eduincluziv.report.event.ReportGeneratedEvent;
import md.eduincluziv.report.factory.ReportCreatorRegistry;
import md.eduincluziv.report.factory.ReportModuleFactoryRegistry;
import md.eduincluziv.report.render.ReportRenderer;
import md.eduincluziv.report.repository.ReportRepository;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.service.StudentAccessPolicy;
import md.eduincluziv.user.api.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class ReportService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReportService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private final ReportRepository reports;
    private final StudentRepository students;
    private final StudentAccessPolicy access;
    private final ReportPeriodStrategyRegistry periods;
    private final ReportModuleFactoryRegistry modules;
    private final ReportCreatorRegistry creators;
    private final ReportRenderer renderer;
    private final DocumentStorage storage;
    private final AuditRecorder audit;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public ReportService(ReportRepository reports, StudentRepository students, StudentAccessPolicy access,
            ReportPeriodStrategyRegistry periods, ReportModuleFactoryRegistry modules, ReportCreatorRegistry creators,
            ReportRenderer renderer, DocumentStorage storage, AuditRecorder audit, Clock clock,
            ApplicationEventPublisher events) {
        this.reports = reports; this.students = students; this.access = access; this.periods = periods;
        this.modules = modules; this.creators = creators; this.renderer = renderer; this.storage = storage;
        this.audit = audit; this.clock = clock; this.events = events;
    }

    @Transactional
    public ReportMetadataResponse create(ActorIdentity actor, CreateReportRequest request) {
        Role currentRole = access.requireProfessional(actor);
        if (request == null || request.type() == null || request.period() == null || request.referenceDate() == null)
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_REQUEST", "Report type, period and reference date are required.");
        ReportType type = request.type();
        var family = modules.create(type);
        family.policy().authorize(actor, currentRole, type);
        if (type == ReportType.INSTITUTIONAL)
            throw new ApiException(HttpStatus.FORBIDDEN, "INSTITUTIONAL_REPORT_POLICY_UNCONFIGURED",
                    "Institutional reporting is unavailable until an aggregation policy is approved.");
        if (request.studentIds() != null) return createAggregate(actor, currentRole, request, family);
        if (request.studentId() == null)
            throw new ApiException(HttpStatus.BAD_REQUEST, "STUDENT_SCOPE_REQUIRED", "A student scope is required.");
        access.requireStudentAssignment(actor, request.studentId());
        if (students.findByIdAndArchivedAtIsNull(request.studentId()).isEmpty()) throw notFound();

        ReportInterval interval = periods.calculate(request.period(), request.referenceDate());
        var generator = creators.get(type).create(family);
        var data = generator.generate(new ReportDataContext(actor, currentRole, request.studentId(), type,
                request.period(), interval));
        byte[] pdf;
        try { pdf = renderer.render(data); }
        catch (IOException | RuntimeException exception) {
            LOGGER.error("Report rendering failed; exceptionType={}", exception.getClass().getName());
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "REPORT_RENDERING_FAILED",
                    "The report could not be generated.");
        }

        return persist(actor, type, request.period(), interval, request.studentId(), pdf);
    }

    @Transactional(readOnly = true)
    public Page<ReportMetadataResponse> list(ActorIdentity actor, UUID studentId, ReportType type,
                                               ReportPeriod period, int page, int size) {
        validatePage(page, size);
        ReportType allowed = allowedType(actor);
        if (type != null && type != allowed) throw forbidden();
        if (studentId == null) {
            return reports.findForCreator(actor.id(), ReportStatus.READY, type == null ? allowed : type, period,
                    PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "generatedAt").and(Sort.by("id"))))
                    .map(ReportService::toResponse);
        }
        access.requireStudentAssignment(actor, studentId);
        return reports.findForStudent(studentId, ReportStatus.READY, type == null ? allowed : type, period,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "generatedAt").and(Sort.by("id"))))
                .map(ReportService::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<ReportStudentOptionResponse> findStudentOptions(ActorIdentity actor, String query,
                                                                int page, int size) {
        access.requireProfessional(actor);
        if (query != null && query.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STUDENT_QUERY", "The search query is too long.");
        }
        validatePage(page, size);
        String normalizedQuery = query == null || query.isBlank() ? null
                : "%" + query.trim().toLowerCase(java.util.Locale.ROOT).replace("!", "!!")
                        .replace("%", "!%").replace("_", "!_") + "%";
        return students.findAllVisibleStudents(normalizedQuery, null, null, false,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "lastName").and(Sort.by("firstName"))))
                .map(student -> new ReportStudentOptionResponse(student.getId(), student.getFirstName(),
                        student.getLastName(), student.getRegistrationCode()));
    }

    @Transactional(readOnly = true)
    public ReportMetadataResponse get(ActorIdentity actor, UUID id) {
        ReportRecord report = reports.findByIdAndStatus(id, ReportStatus.READY).orElseThrow(this::notFound);
        authorize(actor, report);
        return toResponse(report);
    }

    @Transactional(readOnly = true)
    public ReportArtifact download(ActorIdentity actor, UUID id) {
        ReportRecord report = reports.findByIdAndStatus(id, ReportStatus.READY).orElseThrow(this::notFound);
        authorize(actor, report);
        byte[] content;
        try (var input = storage.read(report.getArtifactStorageKey())) {
            content = input.readAllBytes();
        } catch (IOException | RuntimeException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "REPORT_ARTIFACT_UNAVAILABLE",
                    "The report artifact is temporarily unavailable.");
        }
        audit.recordSensitiveAccess(actor.id(), "REPORT_DOWNLOADED", "REPORT", report.getId(), "SUCCEEDED");
        var format = ReportOutputCatalog.INSTANCE.formatFor(report.getType());
        return new ReportArtifact(content, "report-" + report.getId() + "." + format.extension(), format.mediaType());
    }

    @Transactional
    public void archive(ActorIdentity actor, UUID id) {
        ReportRecord report = reports.findByIdAndStatus(id, ReportStatus.READY).orElseThrow(this::notFound);
        authorize(actor, report);
        if (!report.getGeneratedByUserId().equals(actor.id())) throw notFound();
        report.archive(clock.instant());
        audit.record(actor.id(), "REPORT_ARCHIVED", "REPORT", report.getId(), "SUCCEEDED");
    }

    private void authorize(ActorIdentity actor, ReportRecord report) {
        Role currentRole = access.requireProfessional(actor);
        if (report.getStudentId() == null && !report.getGeneratedByUserId().equals(actor.id())) throw notFound();
        if (report.getStudentId() != null) access.requireStudentAssignment(actor, report.getStudentId());
        modules.create(report.getType()).policy().authorize(actor, currentRole, report.getType());
    }

    private ReportMetadataResponse createAggregate(ActorIdentity actor, Role currentRole, CreateReportRequest request,
                                                    md.eduincluziv.report.factory.ReportModuleBundle family) {
        if (request.studentId() != null) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_SCOPE",
                "Specify either a single student or an aggregate student selection.");
        List<Student> selectedStudents;
        if (request.studentIds().isEmpty()) {
            selectedStudents = students.findAllByArchivedAtIsNullOrderByLastNameAscFirstNameAsc();
        } else {
            if (new HashSet<>(request.studentIds()).size() != request.studentIds().size()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_SCOPE", "Duplicate students are not allowed.");
            }
            selectedStudents = students.findAllById(request.studentIds());
            if (selectedStudents.size() != request.studentIds().size()
                    || selectedStudents.stream().anyMatch(student -> student.getArchivedAt() != null)) throw notFound();
            Map<UUID, Student> byId = selectedStudents.stream().collect(java.util.stream.Collectors.toMap(
                    Student::getId, student -> student));
            selectedStudents = request.studentIds().stream().map(byId::get).toList();
        }
        if (selectedStudents.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "NO_ACTIVE_STUDENTS",
                "No active students are available for the requested report.");

        ReportInterval interval = periods.calculate(request.period(), request.referenceDate());
        var generator = creators.get(request.type()).create(family);
        var data = generator.generateAggregate(actor, currentRole, request.period(), interval,
                selectedStudents.stream().map(student -> new ReportStudentIdentity(student.getId(),
                        student.getFirstName(), student.getLastName(), student.getRegistrationCode())).toList(),
                request.studentIds().isEmpty());
        byte[] pdf;
        try { pdf = renderer.render(data); }
        catch (IOException | RuntimeException exception) {
            LOGGER.error("Report rendering failed; exceptionType={}", exception.getClass().getName());
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "REPORT_RENDERING_FAILED",
                    "The report could not be generated.");
        }
        return persist(actor, request.type(), request.period(), interval, null, pdf);
    }

    private ReportMetadataResponse persist(ActorIdentity actor, ReportType type, ReportPeriod period,
                                           ReportInterval interval, UUID studentId, byte[] pdf) {
        String key = UUID.randomUUID().toString();
        try { storage.store(key, new ByteArrayInputStream(pdf)); }
        catch (IOException | RuntimeException exception) {
            cleanup(key);
            LOGGER.error("Report artifact storage failed; exceptionType={}", exception.getClass().getName());
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "REPORT_STORAGE_FAILED",
                    "The report artifact could not be stored.");
        }
        registerRollbackCleanup(key);
        ReportRecord saved = reports.saveAndFlush(new ReportRecord(type, period, interval.startDate(),
                interval.endDate(), interval.academicYear(), studentId, actor.id(), clock.instant(), key));
        audit.record(actor.id(), "REPORT_GENERATED", "REPORT", saved.getId(), "SUCCEEDED");
        ReportGeneratedEvent event = new ReportGeneratedEvent(saved.getId(), actor.id(), saved.getGeneratedAt());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { events.publishEvent(event); }
        });
        return toResponse(saved);
    }

    private ReportType allowedType(ActorIdentity actor) {
        return switch (access.requireProfessional(actor)) {
            case PSYCHOLOGIST -> ReportType.PSYCHOLOGICAL;
            case PSYCHOPEDAGOGUE -> ReportType.PSYCHOPEDAGOGICAL;
            case SUPPORT_TEACHER -> ReportType.SUPPORT_TEACHER;
            default -> throw forbidden();
        };
    }
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE)
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
    }
    private void registerRollbackCleanup(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) { if (status != STATUS_COMMITTED) cleanup(key); }
        });
    }
    private void cleanup(String key) {
        try { storage.delete(key); }
        catch (IOException | RuntimeException exception) {
            LOGGER.error("Report artifact cleanup failed; exceptionType={}", exception.getClass().getName());
        }
    }
    private ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "REPORT_TYPE_FORBIDDEN", "The requested report is unavailable.");
    }
    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND", "The requested report was not found.");
    }
    private static ReportMetadataResponse toResponse(ReportRecord report) {
        return new ReportMetadataResponse(report.getId(), report.getType(), report.getPeriod(), report.getStartDate(),
                report.getEndDate(), report.getAcademicYear(), report.getStudentId(), report.getGeneratedByUserId(),
                report.getGeneratedAt(), report.getStatus());
    }
}
