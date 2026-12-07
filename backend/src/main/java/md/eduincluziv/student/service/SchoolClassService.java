package md.eduincluziv.student.service;

import java.time.Clock;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.dto.SchoolClassRequest;
import md.eduincluziv.student.dto.SchoolClassResponse;
import md.eduincluziv.student.entity.SchoolClass;
import md.eduincluziv.student.repository.SchoolClassRepository;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SchoolClassService {

    private static final java.util.Set<Role> CLASS_READER_ROLES = java.util.Set.of(
            Role.ADMIN, Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER);

    private final SchoolClassRepository classes;
    private final UserAccessService users;
    private final AuditService audit;
    private final Clock clock;

    public SchoolClassService(SchoolClassRepository classes, UserAccessService users, AuditService audit, Clock clock) {
        this.classes = classes;
        this.users = users;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<SchoolClassResponse> findActive(AuthenticatedUser actor, String academicYear, int page, int size) {
        requireClassReader(actor);
        PageRequest pageable = pageRequest(page, size);
        Page<SchoolClass> result = academicYear == null || academicYear.isBlank()
                ? classes.findByArchivedAtIsNull(pageable)
                : classes.findByArchivedAtIsNullAndAcademicYearIgnoreCase(academicYear.trim(), pageable);
        return result.map(SchoolClassService::toResponse);
    }

    @Transactional
    public SchoolClassResponse create(AuthenticatedUser actor, SchoolClassRequest request) {
        requireAdministrator(actor);
        String name = request.name().trim();
        String year = request.academicYear().trim();
        if (classes.existsByNameIgnoreCaseAndAcademicYearIgnoreCase(name, year)) {
            throw duplicateClass();
        }
        SchoolClass schoolClass;
        try {
            schoolClass = classes.saveAndFlush(new SchoolClass(name, year, clock.instant()));
        } catch (DataIntegrityViolationException exception) {
            throw duplicateClass();
        }
        audit.record(actor.id(), "SCHOOL_CLASS_CREATED", "SCHOOL_CLASS", schoolClass.getId(), "SUCCEEDED");
        return toResponse(schoolClass);
    }

    @Transactional
    public SchoolClassResponse update(AuthenticatedUser actor, UUID classId, SchoolClassRequest request) {
        requireAdministrator(actor);
        SchoolClass schoolClass = getActiveClass(classId);
        String name = request.name().trim();
        String year = request.academicYear().trim();
        if (classes.existsByNameIgnoreCaseAndAcademicYearIgnoreCaseAndIdNot(name, year, classId)) {
            throw duplicateClass();
        }
        schoolClass.update(name, year, clock.instant());
        try {
            classes.flush();
        } catch (DataIntegrityViolationException exception) {
            throw duplicateClass();
        }
        audit.record(actor.id(), "SCHOOL_CLASS_UPDATED", "SCHOOL_CLASS", classId, "SUCCEEDED");
        return toResponse(schoolClass);
    }

    @Transactional
    public void archive(AuthenticatedUser actor, UUID classId) {
        requireAdministrator(actor);
        SchoolClass schoolClass = getActiveClass(classId);
        schoolClass.archive(clock.instant());
        audit.record(actor.id(), "SCHOOL_CLASS_ARCHIVED", "SCHOOL_CLASS", classId, "SUCCEEDED");
    }

    private void requireAdministrator(AuthenticatedUser actor) {
        users.requireActiveRole(actor.id(), java.util.Set.of(Role.ADMIN));
        if (actor.role() != Role.ADMIN) {
            throw accessDenied();
        }
    }

    private void requireClassReader(AuthenticatedUser actor) {
        Role currentRole = users.requireActiveRole(actor.id(), CLASS_READER_ROLES);
        if (currentRole != actor.role()) {
            throw accessDenied();
        }
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "academicYear").and(Sort.by("name")));
    }

    private SchoolClass getActiveClass(UUID classId) {
        return classes.findByIdAndArchivedAtIsNull(classId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "CLASS_NOT_FOUND", "The requested class was not found."));
    }

    private ApiException duplicateClass() {
        return new ApiException(HttpStatus.CONFLICT, "CLASS_ALREADY_EXISTS",
                "A class with this name already exists for the academic year.");
    }

    private ApiException accessDenied() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not authorized to access this resource.");
    }

    private static SchoolClassResponse toResponse(SchoolClass schoolClass) {
        return new SchoolClassResponse(schoolClass.getId(), schoolClass.getName(), schoolClass.getAcademicYear(),
                schoolClass.getCreatedAt(), schoolClass.getUpdatedAt());
    }
}
