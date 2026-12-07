package md.eduincluziv.dashboard.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import md.eduincluziv.dashboard.dto.AdministratorDashboardResponse;
import md.eduincluziv.dashboard.service.DashboardService;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import org.junit.jupiter.api.Test;

class DashboardControllerTest {
    @Test
    void marksSensitiveDashboardResponsePrivateAndNonCacheable() {
        DashboardService service = mock(DashboardService.class);
        DashboardController controller = new DashboardController(service);
        AuthenticatedUser actor = new AuthenticatedUser(UUID.randomUUID(), "admin@example.org", "Admin", "hash", Role.ADMIN);
        when(service.getDashboard(actor)).thenReturn(new AdministratorDashboardResponse(Role.ADMIN,
                "Administrative overview", Instant.EPOCH, 0, 0, 0, Map.of()));

        var response = controller.get(actor);

        assertTrue(response.getHeaders().getCacheControl().contains("private"));
        assertTrue(response.getHeaders().getCacheControl().contains("no-store"));
        verify(service).getDashboard(actor);
    }
}
