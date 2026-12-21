package md.eduincluziv.student.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.dto.CreateStudentRequest;
import md.eduincluziv.student.dto.StudentAssignmentRequest;
import md.eduincluziv.student.dto.StudentAssignmentResponse;
import md.eduincluziv.student.dto.StudentResponse;
import md.eduincluziv.student.dto.UpdateStudentRequest;
import md.eduincluziv.student.entity.SchoolClass;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.entity.StudentSpecialistAssignment;
import md.eduincluziv.student.repository.SchoolClassRepository;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentService {

    private static final Set<Role> PROFESSIONAL_ROLES = Set.of(
            Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER);

    private final StudentRepository students;
    private final SchoolClassRepository classes;
    private final StudentSpecialistAssignmentRepository assignments;
    private final StudentAccessPolicy accessPolicy;
    private final UserAccessQuery users;
    private final AuditRecorder audit;
    private final Clock clock;

    public StudentService(StudentRepository students, SchoolClassRepository classes,
                          StudentSpecialistAssignmentRepository assignments, StudentAccessPolicy accessPolicy,
                          UserAccessQuery users, AuditRecorder audit, Clock clock) {
        this.students = students;
        this.classes = classes;
        this.assignments = assignments;
        this.accessPolicy = accessPolicy;
        this.users = users;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<StudentResponse> findAssigned(ActorIdentity actor, String query, StudentStatus status,
                                               UUID classId, boolean includeArchived, int page, int size) {
        return findAssigned(actor, query, status, classId, false, includeArchived, page, size);
    }

    @Transactional(readOnly = true)
    public Page<StudentResponse> findAssigned(ActorIdentity actor, String query, StudentStatus status,
                                               UUID classId, boolean assignedOnly, boolean includeArchived,
                                               int page, int size) {
        Role currentRole = accessPolicy.requireProfessional(actor);
        if (query != null && query.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STUDENT_QUERY", "The search query is too long.");
        }
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
        }
        String normalizedQuery = query == null || query.isBlank()
                ? null : "%" + escapeLikePattern(query.trim().toLowerCase(java.util.Locale.ROOT)) + "%";
        StudentStatus effectiveStatus = currentRole == Role.PSYCHOLOGIST ? status : StudentStatus.CES;
        PageRequest pageRequest = PageRequest.of(page, size,
                Sort.by(Sort.Direction.ASC, "lastName").and(Sort.by("firstName")));
        if (currentRole == Role.PSYCHOLOGIST && !assignedOnly) {
            Page<Student> result = students.findAllVisibleStudents(normalizedQuery, effectiveStatus, classId,
                    includeArchived, pageRequest);
            Set<UUID> pageStudentIds = result.getContent().stream().map(Student::getId)
                    .collect(java.util.stream.Collectors.toSet());
            Set<UUID> assignedIds = pageStudentIds.isEmpty()
                    ? Set.of()
                    : assignments.findActiveAssignmentStudentIds(actor.id(), pageStudentIds);
            return result.map(student -> toResponse(student, assignedIds.contains(student.getId())));
        }

        Page<Student> result = students.findAssignedStudents(actor.id(), normalizedQuery, effectiveStatus, classId,
                includeArchived, pageRequest);
        return result.map(student -> toResponse(student, true));
    }

    @Transactional(readOnly = true)
    public StudentResponse findById(ActorIdentity actor, UUID studentId) {
        accessPolicy.requireStudentAssignment(actor, studentId);
        Student student = students.findById(studentId).orElseThrow(this::studentNotFound);
        return toResponse(student);
    }

    @Transactional
    public StudentResponse create(ActorIdentity actor, CreateStudentRequest request) {
        accessPolicy.requireProfessional(actor);
        String registrationCode = Student.normalizeRegistrationCode(request.registrationCode());
        if (students.existsByRegistrationCodeIgnoreCase(registrationCode)) {
            throw duplicateRegistrationCode();
        }
        SchoolClass schoolClass = getActiveClassOrNull(request.schoolClassId());
        Student student;
        try {
            student = students.saveAndFlush(new Student(registrationCode, request.firstName(), request.lastName(),
                    requirePastOrPresent(request.dateOfBirth()), requireStatus(request.status()), schoolClass,
                    actor.id(), clock.instant()));
        } catch (DataIntegrityViolationException exception) {
            throw duplicateRegistrationCode();
        }
        assignments.saveAndFlush(new StudentSpecialistAssignment(student, actor.id(), actor.id(), clock.instant()));
        audit.record(actor.id(), "STUDENT_CREATED", "STUDENT", student.getId(), "SUCCEEDED");
        audit.record(actor.id(), "STUDENT_ASSIGNMENT_CREATED", "STUDENT", student.getId(), "SUCCEEDED");
        return toResponse(student);
    }

    @Transactional
    public StudentResponse update(ActorIdentity actor, UUID studentId, UpdateStudentRequest request) {
        accessPolicy.requireStudentAssignment(actor, studentId);
        Student student = students.findById(studentId).orElseThrow(this::studentNotFound);
        if (student.getArchivedAt() != null) {
            throw archivedStudent();
        }
        SchoolClass schoolClass = getActiveClassOrNull(request.schoolClassId());
        try {
            student.update(request.firstName(), request.lastName(), requirePastOrPresent(request.dateOfBirth()),
                    requireStatus(request.status()), schoolClass, clock.instant());
        } catch (IllegalStateException exception) {
            throw archivedStudent();
        }
        audit.record(actor.id(), "STUDENT_UPDATED", "STUDENT", studentId, "SUCCEEDED");
        return toResponse(student);
    }

    @Transactional
    public StudentResponse archive(ActorIdentity actor, UUID studentId) {
        accessPolicy.requireStudentAssignment(actor, studentId);
        Student student = students.findById(studentId).orElseThrow(this::studentNotFound);
        try {
            student.archive(actor.id(), clock.instant());
        } catch (IllegalStateException exception) {
            throw archivedStudent();
        }
        audit.record(actor.id(), "STUDENT_ARCHIVED", "STUDENT", studentId, "SUCCEEDED");
        return toResponse(student);
    }

    @Transactional(readOnly = true)
    public List<StudentAssignmentResponse> assignmentHistory(ActorIdentity actor, UUID studentId) {
        accessPolicy.requireAdministrator(actor);
        if (!students.existsById(studentId)) {
            throw studentNotFound();
        }
        return assignments.findHistoryByStudentId(studentId).stream().map(StudentService::toAssignmentResponse).toList();
    }

    @Transactional
    public StudentAssignmentResponse assignSpecialist(ActorIdentity actor, UUID studentId,
                                                       StudentAssignmentRequest request) {
        accessPolicy.requireAdministrator(actor);
        Student student = students.findForAssignmentChange(studentId)
                .filter(value -> value.getArchivedAt() == null).orElseThrow(this::studentNotFound);
        users.requireActiveRole(request.specialistUserId(), PROFESSIONAL_ROLES);
        if (assignments.hasActiveAssignment(studentId, request.specialistUserId())) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_ASSIGNMENT_EXISTS",
                    "The specialist is already assigned to this student.");
        }
        StudentSpecialistAssignment assignment;
        try {
            assignment = assignments.saveAndFlush(
                    new StudentSpecialistAssignment(student, request.specialistUserId(), actor.id(), clock.instant()));
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_ASSIGNMENT_EXISTS",
                    "The specialist is already assigned to this student.");
        }
        audit.record(actor.id(), "STUDENT_ASSIGNMENT_CREATED", "STUDENT", studentId, "SUCCEEDED");
        return toAssignmentResponse(assignment);
    }

    @Transactional
    public void revokeAssignment(ActorIdentity actor, UUID studentId, UUID assignmentId) {
        accessPolicy.requireAdministrator(actor);
        students.findForAssignmentChange(studentId).orElseThrow(this::studentNotFound);
        StudentSpecialistAssignment assignment = assignments.findActiveByIds(studentId, assignmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSIGNMENT_NOT_FOUND",
                        "The requested assignment was not found."));
        assignment.revoke(actor.id(), clock.instant());
        audit.record(actor.id(), "STUDENT_ASSIGNMENT_REVOKED", "STUDENT", studentId, "SUCCEEDED");
    }

    private SchoolClass getActiveClassOrNull(UUID classId) {
        if (classId == null) {
            return null;
        }
        return classes.findByIdAndArchivedAtIsNull(classId).orElseThrow(() ->
                new ApiException(HttpStatus.BAD_REQUEST, "CLASS_NOT_AVAILABLE", "The selected class is not available."));
    }

    private LocalDate requirePastOrPresent(LocalDate dateOfBirth) {
        if (dateOfBirth == null || dateOfBirth.isAfter(LocalDate.now(clock))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_OF_BIRTH", "Date of birth must not be in the future.");
        }
        return dateOfBirth;
    }

    private String escapeLikePattern(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private StudentStatus requireStatus(StudentStatus status) {
        if (status == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STUDENT_STATUS", "A valid student status is required.");
        }
        return status;
    }

    private ApiException duplicateRegistrationCode() {
        return new ApiException(HttpStatus.CONFLICT, "REGISTRATION_CODE_EXISTS",
                "A student with this registration code already exists.");
    }

    private ApiException studentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "The requested student was not found.");
    }

    private ApiException archivedStudent() {
        return new ApiException(HttpStatus.CONFLICT, "STUDENT_ARCHIVED", "Archived student records cannot be changed.");
    }

    private static StudentResponse toResponse(Student student) {
        return toResponse(student, true);
    }

    private static StudentResponse toResponse(Student student, boolean assignedToCurrentUser) {
        SchoolClass schoolClass = student.getSchoolClass();
        return new StudentResponse(student.getId(), student.getRegistrationCode(), student.getFirstName(),
                student.getLastName(), student.getDateOfBirth(), student.getStatus(),
                schoolClass == null ? null : schoolClass.getId(),
                schoolClass == null ? null : schoolClass.getName(),
                schoolClass == null ? null : schoolClass.getAcademicYear(), student.getArchivedAt(),
                student.getCreatedAt(), student.getUpdatedAt(), assignedToCurrentUser);
    }

    private static StudentAssignmentResponse toAssignmentResponse(StudentSpecialistAssignment assignment) {
        return new StudentAssignmentResponse(assignment.getId(), assignment.getSpecialistUserId(),
                assignment.getAssignedByUserId(), assignment.getAssignedAt(), assignment.getRevokedAt(),
                assignment.getRevokedByUserId());
    }

}
