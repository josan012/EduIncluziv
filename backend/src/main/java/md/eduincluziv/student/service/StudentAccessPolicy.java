package md.eduincluziv.student.service;

import java.util.Set;
import java.util.Collection;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class StudentAccessPolicy {

    private static final Set<Role> PROFESSIONAL_ROLES = Set.of(
            Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER);

    private final StudentSpecialistAssignmentRepository assignments;
    private final UserAccessQuery users;

    public StudentAccessPolicy(StudentSpecialistAssignmentRepository assignments, UserAccessQuery users) {
        this.assignments = assignments;
        this.users = users;
    }

    public Role requireProfessional(ActorIdentity actor) {
        return users.requireActiveRole(actor.id(), PROFESSIONAL_ROLES);
    }

    public void requireAdministrator(ActorIdentity actor) {
        users.requireActiveRole(actor.id(), Set.of(Role.ADMIN));
    }

    public void requireClassReader(ActorIdentity actor) {
        users.requireActiveRole(actor.id(),
                Set.of(Role.ADMIN, Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER));
    }

    public void requireStudentAssignment(ActorIdentity actor, UUID studentId) {
        requireProfessional(actor);
        if (!assignments.hasActiveAssignment(studentId, actor.id())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "The requested student was not found.");
        }
    }

    public void requireStudentAssignments(ActorIdentity actor, Collection<UUID> studentIds) {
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
    public void requireSessionStudentScope(ActorIdentity actor, Collection<UUID> studentIds,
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
