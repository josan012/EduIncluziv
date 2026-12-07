package md.eduincluziv.dashboard.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.appointment.repository.AppointmentRepository;
import md.eduincluziv.dashboard.dto.AdministratorDashboardResponse;
import md.eduincluziv.dashboard.dto.ProfessionalDashboardResponse;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.factory.DashboardRoleProfile;
import md.eduincluziv.report.factory.ReportModuleFactoryRegistry;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.student.domain.StudentStatus;
import md.eduincluziv.student.repository.StudentRepository;
import md.eduincluziv.student.repository.StudentStatusCountProjection;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.repository.AdminDashboardCountsProjection;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.user.service.UserAccessService;
import org.junit.jupiter.api.Test;

class DashboardServiceTest {
    private final UserAccessService access = mock(UserAccessService.class);
    private final ReportModuleFactoryRegistry profiles = mock(ReportModuleFactoryRegistry.class);
    private final StudentRepository students = mock(StudentRepository.class);
    private final AppointmentRepository appointments = mock(AppointmentRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final DashboardService service = new DashboardService(access, profiles, students, appointments, users, audit, clock);

    @Test
    void professionalDashboardUsesAllActiveStudentsForChartAndKeepsAssignedTotalScoped() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(userId, "psych@example.org", "Psych", "hash", Role.PSYCHOLOGIST);
        when(access.requireActiveRole(userId, Set.of(Role.ADMIN, Role.PSYCHOLOGIST,
                Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER))).thenReturn(Role.PSYCHOLOGIST);
        when(profiles.dashboardProfile(Role.PSYCHOLOGIST)).thenReturn(
                new DashboardRoleProfile(Role.PSYCHOLOGIST, ReportType.PSYCHOLOGICAL, "Psychology"));
        StudentStatusCountProjection assignedCes = projection(StudentStatus.CES, 2);
        StudentStatusCountProjection assignedRisk = projection(StudentStatus.AT_RISK, 1);
        StudentStatusCountProjection allCes = projection(StudentStatus.CES, 19);
        StudentStatusCountProjection allRisk = projection(StudentStatus.AT_RISK, 4);
        StudentStatusCountProjection allNormal = projection(StudentStatus.NORMAL, 6);
        when(students.countActiveAssignedByStatus(userId)).thenReturn(List.of(assignedCes, assignedRisk));
        when(students.countActiveByStatus()).thenReturn(List.of(allCes, allRisk, allNormal));
        when(appointments.findNextAuthorizedUpcoming(eq(userId), eq(clock.instant()), any())).thenReturn(List.of());

        ProfessionalDashboardResponse result = (ProfessionalDashboardResponse) service.getDashboard(actor);

        assertEquals(3, result.students().assignedTotal());
        assertEquals(19, result.students().ces());
        assertEquals(4, result.students().atRisk());
        assertEquals(6, result.students().normal());
        verify(students).countActiveAssignedByStatus(userId);
        verify(students).countActiveByStatus();
        verify(appointments).findNextAuthorizedUpcoming(eq(userId), eq(clock.instant()), any());
        verify(audit).recordSensitiveAccess(userId, "DASHBOARD_READ", "DASHBOARD", null, "SUCCEEDED");
    }

    @Test
    void administratorDashboardContainsAdministrativeMetricsOnly() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(userId, "admin@example.org", "Admin", "hash", Role.ADMIN);
        when(access.requireActiveRole(userId, Set.of(Role.ADMIN, Role.PSYCHOLOGIST,
                Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER))).thenReturn(Role.ADMIN);
        when(profiles.dashboardProfile(Role.ADMIN)).thenReturn(
                new DashboardRoleProfile(Role.ADMIN, ReportType.INSTITUTIONAL, "Admin"));
        AdminDashboardCountsProjection counts = mock(AdminDashboardCountsProjection.class);
        when(counts.getRegisteredAccounts()).thenReturn(20L);
        when(counts.getAwaitingRoleAssignment()).thenReturn(4L);
        when(counts.getSuspendedAccounts()).thenReturn(2L);
        when(users.findDashboardCounts()).thenReturn(counts);

        AdministratorDashboardResponse result = (AdministratorDashboardResponse) service.getDashboard(actor);

        assertEquals(20, result.registeredAccounts());
        assertEquals(4, result.awaitingRoleAssignment());
        assertEquals(2, result.suspendedAccounts());
        verifyNoInteractions(students, appointments);
    }

    @Test
    void noRoleCannotReachDashboardRepositories() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser actor = new AuthenticatedUser(userId, "user@example.org", "User", "hash", Role.NO_ROLE);
        when(access.requireActiveRole(any(), anySet())).thenThrow(new md.eduincluziv.common.exception.ApiException(
                org.springframework.http.HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Denied."));

        assertThrows(md.eduincluziv.common.exception.ApiException.class, () -> service.getDashboard(actor));
        verifyNoInteractions(profiles, students, appointments, users, audit);
    }

    private StudentStatusCountProjection projection(StudentStatus status, long count) {
        StudentStatusCountProjection result = mock(StudentStatusCountProjection.class);
        when(result.getStatus()).thenReturn(status);
        when(result.getCount()).thenReturn(count);
        return result;
    }
}
