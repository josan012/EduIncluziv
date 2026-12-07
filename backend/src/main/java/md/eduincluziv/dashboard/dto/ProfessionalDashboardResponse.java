package md.eduincluziv.dashboard.dto;

import java.time.Instant;
import java.util.List;
import md.eduincluziv.user.domain.Role;

public record ProfessionalDashboardResponse(Role role, String heading, Instant generatedAt,
                                            StudentDashboardSummary students,
                                            List<UpcomingAppointmentSummary> upcomingAppointments)
        implements DashboardResponse {
    public ProfessionalDashboardResponse {
        upcomingAppointments = List.copyOf(upcomingAppointments);
    }
}
