package md.eduincluziv.dashboard.controller;

import md.eduincluziv.dashboard.dto.DashboardResponse;
import md.eduincluziv.dashboard.service.DashboardService;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {
    private final DashboardService dashboards;

    public DashboardController(DashboardService dashboards) {
        this.dashboards = dashboards;
    }

    @GetMapping
    public ResponseEntity<DashboardResponse> get(@AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(dashboards.getDashboard(actor));
    }
}
