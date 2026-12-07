package md.eduincluziv.student.service;

import java.util.Set;
import java.util.Collection;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class StudentAccessPolicy {

    private static final Set<Role> PROFESSIONAL_ROLES = Set.of(
            Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER);

    private final StudentSpecialistAssignmentRepository assignments;
    private final UserAccessService users;

    public StudentAccessPolicy(StudentSpecialistAssignmentRepository assignments, UserAccessService users) {
        this.assignments = assignments;
        this.users = users;
    }

    public Role requireProfessional(AuthenticatedUser actor) {
        Role actualRole = users.requireActiveRole(actor.id(), PROFESSIONAL_ROLES);
        if (actualRole != actor.role()) {
            throw accessDenied();
        }
        return actualRole;
    }

    public void requireAdministrator(AuthenticatedUser actor) {
        Role actualRole = users.requireActiveRole(actor.id(), Set.of(Role.ADMIN));
        if (actualRole != actor.role()) {
            throw accessDenied();
        }
    }

    public void requireClassReader(AuthenticatedUser actor) {
        Role actualRole = users.requireActiveRole(actor.id(),
                Set.of(Role.ADMIN, Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER));
        if (actualRole != actor.role()) {
            throw accessDenied();
        }
    }

    public void requireStudentAssignment(AuthenticatedUser actor, UUID studentId) {
        requireProfessional(actor);
        if (!assignments.hasActiveAssignment(studentId, actor.id())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "The requested student was not found.");
        }
    }

    public void requireStudentAssignments(AuthenticatedUser actor, Collection<UUID> studentIds) {
        requireProfessional(actor);
        requireValidStudentScope(studentIds);
        Set<UUID> uniqueStudentIds = Set.copyOf(studentIds);
        if (!assignments.findActiveAssignedStudentIds(actor.id(), uniqueStudentIds).containsAll(uniqueStudentIds)) {
            throw studentNotFound();
        }
    }

    /**
     * Session creation is a psychologist-wide workflow. A psychologist may select any active
     * student for a new session and may continue managing their own sessions after assignment
     * changes. Reading another specialist's session still requires current assignments.
     */
    public void requireSessionStudentScope(AuthenticatedUser actor, Collection<UUID> studentIds,
                                           UUID responsibleSpecialistId) {
        Role role = requireProfessional(actor);
        requireValidStudentScope(studentIds);
        if (role == Role.PSYCHOLOGIST
                && (responsibleSpecialistId == null || actor.id().equals(responsibleSpecialistId))) {
            return;
        }
        Set<UUID> uniqueStudentIds = Set.copyOf(studentIds);
        if (!assignments.findActiveAssignedStudentIds(actor.id(), uniqueStudentIds).containsAll(uniqueStudentIds)) {
            throw studentNotFound();
        }
    }

    private void requireValidStudentScope(Collection<UUID> studentIds) {
        if (studentIds == null || studentIds.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STUDENT_SCOPE", "At least one student is required.");
        }
        if (studentIds.stream().anyMatch(java.util.Objects::isNull)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STUDENT_SCOPE", "Student identifiers are required.");
        }
        Set<UUID> uniqueStudentIds = Set.copyOf(studentIds);
        if (uniqueStudentIds.size() != studentIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STUDENT_SCOPE", "Duplicate students are not allowed.");
        }
    }

    private ApiException studentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "The requested student was not found.");
    }

    private ApiException accessDenied() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not authorized to access this resource.");
    }
}
