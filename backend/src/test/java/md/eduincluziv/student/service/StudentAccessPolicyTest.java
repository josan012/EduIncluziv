package md.eduincluziv.student.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class StudentAccessPolicyTest {

    @Test
    void requiresCurrentProfessionalRoleAndAnActiveStudentAssignment() {
        UUID userId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(userId, "worker@example.org", "Worker", "", Role.PSYCHOLOGIST);
        UserAccessService users = mock(UserAccessService.class);
        StudentSpecialistAssignmentRepository assignments = mock(StudentSpecialistAssignmentRepository.class);
        when(users.requireActiveRole(userId, java.util.Set.of(
                Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER))).thenReturn(Role.PSYCHOLOGIST);
        when(assignments.hasActiveAssignment(studentId, userId)).thenReturn(false);
        StudentAccessPolicy policy = new StudentAccessPolicy(assignments, users);

        ApiException exception = assertThrows(ApiException.class,
                () -> policy.requireStudentAssignment(actor, studentId));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        assertEquals("STUDENT_NOT_FOUND", exception.getCode());
        verify(assignments).hasActiveAssignment(studentId, userId);
    }
}
