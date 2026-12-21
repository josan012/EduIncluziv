package md.eduincluziv.student.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class StudentAccessPolicyTest {

    @Test
    void requiresCurrentProfessionalRoleAndAnActiveStudentAssignment() {
        UUID userId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(userId, "worker@example.org", "Worker", "", Role.PSYCHOLOGIST);
        UserAccessQuery users = mock(UserAccessQuery.class);
        StudentSpecialistAssignmentRepository assignments = mock(StudentSpecialistAssignmentRepository.class);
        StudentRepository students = existingStudents();
        when(users.requireActiveRole(userId, java.util.Set.of(
                Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER))).thenReturn(Role.PSYCHOLOGIST);
        when(assignments.hasActiveAssignment(studentId, userId)).thenReturn(false);
        StudentAccessPolicy policy = new StudentAccessPolicy(assignments, students, users);

        ApiException exception = assertThrows(ApiException.class,
                () -> policy.requireStudentAssignment(actor, studentId));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        assertEquals("STUDENT_NOT_FOUND", exception.getCode());
        verify(assignments).hasActiveAssignment(studentId, userId);
    }

    @Test
    void psychologistSessionOwnerCanManageParticipantsWithoutIndividualAssignments() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(
                userId, "worker@example.org", "Worker", "", Role.PSYCHOLOGIST);
        UUID firstStudent = UUID.randomUUID();
        UUID secondStudent = UUID.randomUUID();
        UserAccessQuery users = mock(UserAccessQuery.class);
        StudentSpecialistAssignmentRepository assignments = mock(StudentSpecialistAssignmentRepository.class);
        when(users.requireActiveRole(userId, Set.of(
                Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER))).thenReturn(Role.PSYCHOLOGIST);
        StudentAccessPolicy policy = new StudentAccessPolicy(assignments, mock(StudentRepository.class), users);

        policy.requireSessionStudentScope(actor, List.of(firstStudent, secondStudent), userId);

        verify(assignments, never()).findActiveAssignedStudentIds(any(), any());
    }

    @Test
    void nonPsychologistSessionAccessRequiresEveryDistinctParticipantAssignment() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(
                userId, "worker@example.org", "Worker", "", Role.SUPPORT_TEACHER);
        UUID assigned = UUID.randomUUID();
        UUID unassigned = UUID.randomUUID();
        UserAccessQuery users = mock(UserAccessQuery.class);
        StudentSpecialistAssignmentRepository assignments = mock(StudentSpecialistAssignmentRepository.class);
        StudentRepository students = existingStudents();
        when(users.requireActiveRole(userId, Set.of(
                Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER))).thenReturn(Role.SUPPORT_TEACHER);
        when(assignments.findActiveAssignedStudentIds(userId, List.of(assigned, unassigned))).thenReturn(Set.of(assigned));
        StudentAccessPolicy policy = new StudentAccessPolicy(assignments, students, users);

        ApiException exception = assertThrows(ApiException.class,
                () -> policy.requireSessionStudentScope(actor, List.of(assigned, unassigned), UUID.randomUUID()));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        assertEquals("STUDENT_NOT_FOUND", exception.getCode());
        verify(assignments).findActiveAssignedStudentIds(userId, List.of(assigned, unassigned));
    }

    @Test
    void sessionScopeRejectsDuplicateParticipantsBeforeQueryingAssignments() {
        UUID userId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(
                userId, "worker@example.org", "Worker", "", Role.PSYCHOPEDAGOGUE);
        UserAccessQuery users = mock(UserAccessQuery.class);
        StudentSpecialistAssignmentRepository assignments = mock(StudentSpecialistAssignmentRepository.class);
        when(users.requireActiveRole(userId, Set.of(
                Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER))).thenReturn(Role.PSYCHOPEDAGOGUE);
        StudentAccessPolicy policy = new StudentAccessPolicy(assignments, mock(StudentRepository.class), users);

        ApiException exception = assertThrows(ApiException.class,
                () -> policy.requireSessionStudentScope(actor, List.of(studentId, studentId), UUID.randomUUID()));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertEquals("INVALID_STUDENT_SCOPE", exception.getCode());
        verify(assignments, never()).findActiveAssignedStudentIds(any(), any());
    }

    @Test
    void reportAndHistoryAssignmentScopeDoesNotAddAnActiveStudentRequirement() {
        UUID userId = UUID.randomUUID();
        UUID firstStudent = UUID.randomUUID();
        UUID secondStudent = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(
                userId, "worker@example.org", "Worker", "", Role.SUPPORT_TEACHER);
        UserAccessQuery users = mock(UserAccessQuery.class);
        StudentSpecialistAssignmentRepository assignments = mock(StudentSpecialistAssignmentRepository.class);
        StudentRepository students = existingStudents();
        when(users.requireActiveRole(userId, Set.of(
                Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER))).thenReturn(Role.SUPPORT_TEACHER);
        when(assignments.findActiveAssignmentStudentIds(userId, List.of(firstStudent, secondStudent)))
                .thenReturn(Set.of(firstStudent, secondStudent));
        StudentAccessPolicy policy = new StudentAccessPolicy(assignments, students, users);

        assertTrue(policy.areAllAssignmentsActive(actor, List.of(firstStudent, secondStudent)));

        verify(assignments).findActiveAssignmentStudentIds(userId, List.of(firstStudent, secondStudent));
        verify(assignments, never()).findActiveAssignedStudentIds(any(), any());
    }

    private StudentRepository existingStudents() {
        StudentRepository students = mock(StudentRepository.class);
        when(students.findForAccess(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            List<UUID> requested = invocation.getArgument(0);
            List<Student> result = new ArrayList<>(requested.size());
            requested.forEach(id -> {
                Student student = mock(Student.class);
                when(student.getId()).thenReturn(id);
                result.add(student);
            });
            return result;
        });
        return students;
    }
}
