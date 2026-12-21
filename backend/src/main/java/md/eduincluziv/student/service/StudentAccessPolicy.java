package md.eduincluziv.student.service;

import java.util.Set;
import java.util.Collection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.student.api.StudentAccessQuery;
import md.eduincluziv.student.api.StudentAccessSummary;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class StudentAccessPolicy implements StudentAccessQuery {

    private static final int ACCESS_BATCH_SIZE = 100;

    private static final Set<Role> PROFESSIONAL_ROLES = Set.of(
            Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER);

    private final StudentSpecialistAssignmentRepository assignments;
    private final StudentRepository students;
    private final UserAccessQuery users;

    public StudentAccessPolicy(StudentSpecialistAssignmentRepository assignments, StudentRepository students,
                               UserAccessQuery users) {
        this.assignments = assignments;
        this.students = students;
        this.users = users;
    }

    @Override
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
        if (students.findForAccess(List.of(studentId)).isEmpty()
                || !assignments.hasActiveAssignment(studentId, actor.id())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "The requested student was not found.");
        }
    }

    @Override
    public void requireAssignedStudent(ActorIdentity actor, UUID studentId) {
        requireStudentAssignment(actor, studentId);
    }

    @Override
    public void requireAssignedStudentForMutation(ActorIdentity actor, UUID studentId) {
        requireProfessional(actor);
        List<Student> locked = students.findForAccess(List.of(studentId));
        if (locked.isEmpty() || !assignments.hasActiveAssignment(studentId, actor.id())) {
            throw studentNotFound();
        }
    }

    @Override
    public Optional<StudentAccessSummary> findActiveAssignedStudentForMutation(ActorIdentity actor,
                                                                               UUID studentId) {
        requireAssignedStudentForMutation(actor, studentId);
        return students.findByIdAndArchivedAtIsNull(studentId).map(StudentAccessPolicy::summary);
    }

    @Override
    public Set<UUID> findAssignedStudentIds(ActorIdentity actor, Collection<UUID> studentIds) {
        requireProfessional(actor);
        requireValidStudentScope(studentIds);
        Set<UUID> authorized = new java.util.HashSet<>();
        List<UUID> values = new ArrayList<>(studentIds);
        for (int start = 0; start < values.size(); start += ACCESS_BATCH_SIZE) {
            List<UUID> batch = values.subList(start, Math.min(start + ACCESS_BATCH_SIZE, values.size()));
            List<UUID> lockedIds = students.findForAccess(batch).stream().map(Student::getId).toList();
            if (!lockedIds.isEmpty()) {
                authorized.addAll(assignments.findActiveAssignmentStudentIds(actor.id(), lockedIds));
            }
        }
        return Set.copyOf(authorized);
    }

    @Override
    public boolean areAllAssignmentsActive(ActorIdentity actor, Collection<UUID> studentIds) {
        requireProfessional(actor);
        requireValidStudentScope(studentIds);
        List<UUID> values = new ArrayList<>(studentIds);
        for (int start = 0; start < values.size(); start += ACCESS_BATCH_SIZE) {
            List<UUID> batch = values.subList(start, Math.min(start + ACCESS_BATCH_SIZE, values.size()));
            List<UUID> lockedIds = students.findForAccess(batch).stream().map(Student::getId).toList();
            if (lockedIds.size() != batch.size()
                    || !assignments.findActiveAssignmentStudentIds(actor.id(), lockedIds).containsAll(batch)) {
                return false;
            }
        }
        return true;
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
        if (!areAllStudentsActivelyAssigned(actor.id(), studentIds)) {
            throw studentNotFound();
        }
    }

    @Override
    public void requireSessionStudentScopeForMutation(ActorIdentity actor, Collection<UUID> studentIds,
                                                      UUID responsibleSpecialistId) {
        Role role = requireProfessional(actor);
        requireValidStudentScope(studentIds);
        boolean psychologistOwner = role == Role.PSYCHOLOGIST
                && (responsibleSpecialistId == null || actor.id().equals(responsibleSpecialistId));
        List<UUID> values = new ArrayList<>(studentIds);
        for (int start = 0; start < values.size(); start += ACCESS_BATCH_SIZE) {
            List<UUID> batch = values.subList(start, Math.min(start + ACCESS_BATCH_SIZE, values.size()));
            List<Student> locked = students.findForAccess(batch);
            if (locked.size() != batch.size()) {
                throw studentNotFound();
            }
            if (!psychologistOwner
                    && !assignments.findActiveAssignedStudentIds(actor.id(), batch).containsAll(batch)) {
                throw studentNotFound();
            }
        }
    }

    @Override
    public List<StudentAccessSummary> findActiveSessionStudentsForWrite(ActorIdentity actor,
                                                                        Collection<UUID> studentIds) {
        requireSessionStudentScopeForMutation(actor, studentIds, null);
        Map<UUID, Student> byId = new HashMap<>();
        List<UUID> values = new ArrayList<>(studentIds);
        for (int start = 0; start < values.size(); start += ACCESS_BATCH_SIZE) {
            for (Student student : students.findForAccess(
                    values.subList(start, Math.min(start + ACCESS_BATCH_SIZE, values.size())))) {
                if (student.getArchivedAt() == null) {
                    byId.put(student.getId(), student);
                }
            }
        }
        if (byId.size() != values.size()) {
            throw studentNotFound();
        }
        return values.stream().map(byId::get).map(StudentAccessPolicy::summary).toList();
    }

    @Override
    public List<StudentAccessSummary> findSessionParticipantSummaries(ActorIdentity actor,
                                                                      Collection<UUID> studentIds,
                                                                      UUID responsibleSpecialistId) {
        requireSessionStudentScope(actor, studentIds, responsibleSpecialistId);
        return findSummaries(studentIds, false);
    }

    @Override
    public List<StudentAccessSummary> findAssignedSummaries(ActorIdentity actor, Collection<UUID> studentIds) {
        if (!areAllAssignmentsActive(actor, studentIds)) {
            throw studentNotFound();
        }
        return findSummaries(studentIds, false);
    }

    private List<StudentAccessSummary> findSummaries(Collection<UUID> studentIds, boolean activeOnly) {
        requireValidStudentScope(studentIds);
        Map<UUID, Student> byId = new HashMap<>();
        List<UUID> values = new ArrayList<>(studentIds);
        for (int start = 0; start < values.size(); start += ACCESS_BATCH_SIZE) {
            List<UUID> batch = values.subList(start, Math.min(start + ACCESS_BATCH_SIZE, values.size()));
            students.findAllById(batch).stream()
                    .filter(student -> !activeOnly || student.getArchivedAt() == null)
                    .forEach(student -> byId.put(student.getId(), student));
        }
        if (byId.size() != values.size()) {
            throw studentNotFound();
        }
        return values.stream().map(byId::get).map(StudentAccessPolicy::summary).toList();
    }

    private boolean areAllStudentsActivelyAssigned(UUID actorId, Collection<UUID> studentIds) {
        List<UUID> values = new ArrayList<>(studentIds);
        for (int start = 0; start < values.size(); start += ACCESS_BATCH_SIZE) {
            List<UUID> batch = values.subList(start, Math.min(start + ACCESS_BATCH_SIZE, values.size()));
            List<UUID> lockedIds = students.findForAccess(batch).stream().map(Student::getId).toList();
            if (lockedIds.size() != batch.size()
                    || !assignments.findActiveAssignedStudentIds(actorId, lockedIds).containsAll(batch)) {
                return false;
            }
        }
        return true;
    }

    private static StudentAccessSummary summary(Student student) {
        return new StudentAccessSummary(student.getId(), student.getFirstName(), student.getLastName(),
                student.getRegistrationCode());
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
