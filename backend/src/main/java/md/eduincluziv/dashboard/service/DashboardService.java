package md.eduincluziv.dashboard.service;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.audit.service.AuditService;
import md.eduincluziv.appointment.entity.Appointment;
import md.eduincluziv.appointment.repository.AppointmentRepository;
import md.eduincluziv.dashboard.dto.AdministratorDashboardResponse;
import md.eduincluziv.dashboard.dto.DashboardResponse;
import md.eduincluziv.dashboard.dto.ProfessionalDashboardResponse;
import md.eduincluziv.dashboard.dto.StudentDashboardSummary;
import md.eduincluziv.dashboard.dto.UpcomingAppointmentSummary;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {
    private static final int UPCOMING_APPOINTMENT_LIMIT = 5;
    private static final Set<Role> DASHBOARD_ROLES = Set.of(Role.ADMIN, Role.PSYCHOLOGIST,
            Role.PSYCHOPEDAGOGUE, Role.SUPPORT_TEACHER);

    private final UserAccessService access;
    private final ReportModuleFactoryRegistry roleComponents;
    private final StudentRepository students;
    private final AppointmentRepository appointments;
    private final UserAccountRepository users;
    private final AuditService audit;
    private final Clock clock;

    public DashboardService(UserAccessService access, ReportModuleFactoryRegistry roleComponents,
                            StudentRepository students, AppointmentRepository appointments,
                            UserAccountRepository users, AuditService audit, Clock clock) {
        this.access = access;
        this.roleComponents = roleComponents;
        this.students = students;
        this.appointments = appointments;
        this.users = users;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(AuthenticatedUser actor) {
        if (actor == null) {
            throw new md.eduincluziv.common.exception.ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "AUTHENTICATION_REQUIRED", "Authentication is required.");
        }
        Role role = access.requireActiveRole(actor.id(), DASHBOARD_ROLES);
        DashboardRoleProfile profile = roleComponents.dashboardProfile(role);
        audit.recordSensitiveAccess(actor.id(), "DASHBOARD_READ", "DASHBOARD", null, "SUCCEEDED");
        Instant generatedAt = clock.instant();
        if (role == Role.ADMIN) {
            return administratorDashboard(profile, generatedAt);
        }
        return professionalDashboard(actor.id(), profile, generatedAt);
    }

    private DashboardResponse professionalDashboard(UUID specialistId, DashboardRoleProfile profile, Instant generatedAt) {
        EnumMap<StudentStatus, Long> counts = new EnumMap<>(StudentStatus.class);
        for (StudentStatus status : StudentStatus.values()) counts.put(status, 0L);
        List<StudentStatusCountProjection> assignedCounts = students.countActiveAssignedByStatus(specialistId);
        long assignedTotal = assignedCounts.stream().mapToLong(StudentStatusCountProjection::getCount).sum();
        for (StudentStatusCountProjection count : students.countActiveByStatus()) {
            counts.put(count.getStatus(), count.getCount());
        }
        List<UpcomingAppointmentSummary> upcoming = appointments
                .findNextAuthorizedUpcoming(specialistId, generatedAt, PageRequest.of(0, UPCOMING_APPOINTMENT_LIMIT))
                .stream().map(DashboardService::toSummary).toList();
        return new ProfessionalDashboardResponse(profile.role(), profile.heading(), generatedAt,
                new StudentDashboardSummary(assignedTotal, counts.get(StudentStatus.CES),
                        counts.get(StudentStatus.AT_RISK), counts.get(StudentStatus.NORMAL)), upcoming);
    }

    private DashboardResponse administratorDashboard(DashboardRoleProfile profile, Instant generatedAt) {
        AdminDashboardCountsProjection counts = users.findDashboardCounts();
        EnumMap<Role, Long> byRole = new EnumMap<>(Role.class);
        byRole.put(Role.ADMIN, counts.getAdministrators());
        byRole.put(Role.PSYCHOLOGIST, counts.getPsychologists());
        byRole.put(Role.PSYCHOPEDAGOGUE, counts.getPsychopedagogues());
        byRole.put(Role.SUPPORT_TEACHER, counts.getSupportTeachers());
        byRole.put(Role.NO_ROLE, counts.getUsersWithoutRole());
        return new AdministratorDashboardResponse(profile.role(), "Administrative overview", generatedAt,
                counts.getRegisteredAccounts(), counts.getAwaitingRoleAssignment(), counts.getSuspendedAccounts(), byRole);
    }

    private static UpcomingAppointmentSummary toSummary(Appointment item) {
        return new UpcomingAppointmentSummary(item.getId(), item.getTitle(), item.getActivityType(),
                item.getStartsAt(), item.getEndsAt(), item.getTimeZoneId(), item.getLocation());
    }
}
