package md.eduincluziv.student.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.List;
import md.eduincluziv.common.audit.AuditRecorder;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.dto.CreateStudentRequest;
import md.eduincluziv.student.entity.Student;
import md.eduincluziv.student.entity.StudentSpecialistAssignment;
import md.eduincluziv.student.repository.SchoolClassRepository;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.repository.StudentSpecialistAssignmentRepository;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

class StudentServiceTest {

    @Test
    void psychologistsSeeAllStudentRowsWhileOtherProfessionalsAreScopedToAssignedCes() {
        for (Role role : List.of(Role.PSYCHOLOGIST, Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER)) {
            UUID userId = UUID.randomUUID();
            AuthenticatedUser actor = new AuthenticatedUser(userId, "worker@example.org", "Worker", "", role);
            StudentRepository students = mock(StudentRepository.class);
            StudentAccessPolicy policy = mock(StudentAccessPolicy.class);
            when(policy.requireProfessional(actor)).thenReturn(role);
            when(students.findAssignedStudents(any(), any(), any(), any(), anyBoolean(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));
            when(students.findAllVisibleStudents(any(), any(), any(), anyBoolean(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));
            StudentService service = new StudentService(students, mock(SchoolClassRepository.class),
                    mock(StudentSpecialistAssignmentRepository.class), policy, mock(UserAccessQuery.class),
                    mock(AuditRecorder.class), Clock.systemUTC());

            service.findAssigned(actor, null, StudentStatus.NORMAL, null, false, 0, 25);

            if (role == Role.PSYCHOLOGIST) {
                verify(students).findAllVisibleStudents(isNull(), eq(StudentStatus.NORMAL), isNull(),
                        eq(false), any(Pageable.class));
            } else {
                verify(students).findAssignedStudents(eq(userId), isNull(), eq(StudentStatus.CES),
                        isNull(), eq(false), any(Pageable.class));
            }
        }
    }

    @Test
    void creationNormalizesIdentifierAndAssignsTheCreatingProfessional() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UUID userId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(userId, "worker@example.org", "Worker", "", Role.SUPPORT_TEACHER);
        StudentRepository students = mock(StudentRepository.class);
        StudentSpecialistAssignmentRepository assignments = mock(StudentSpecialistAssignmentRepository.class);
        StudentAccessPolicy policy = mock(StudentAccessPolicy.class);
        when(students.existsByRegistrationCodeIgnoreCase("REG-002")).thenReturn(false);
        when(students.saveAndFlush(any(Student.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(assignments.saveAndFlush(any(StudentSpecialistAssignment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        StudentService service = new StudentService(students, mock(SchoolClassRepository.class), assignments,
                policy, mock(UserAccessQuery.class), mock(AuditRecorder.class), Clock.fixed(now, ZoneOffset.UTC));

        var response = service.create(actor, new CreateStudentRequest(" reg-002 ", "Mihai", "Ionescu",
                LocalDate.of(2014, 3, 2), StudentStatus.AT_RISK, null));

        assertEquals("REG-002", response.registrationCode());
        assertEquals(StudentStatus.AT_RISK, response.status());
        verify(policy).requireProfessional(actor);
        verify(assignments).saveAndFlush(org.mockito.ArgumentMatchers.argThat(assignment ->
                assignment.getSpecialistUserId().equals(userId)
                        && assignment.getAssignedByUserId().equals(userId)));
        verify(students).saveAndFlush(org.mockito.ArgumentMatchers.argThat(student ->
                student.getRegistrationCode().equals("REG-002")));
    }
}
