package md.eduincluziv.notification.controller;

import java.util.UUID;
import md.eduincluziv.notification.dto.NotificationResponse;
import md.eduincluziv.notification.dto.ReadAllNotificationsResponse;
import md.eduincluziv.notification.service.NotificationService;
import md.eduincluziv.security.AuthenticatedUser;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService notifications;
    public NotificationController(NotificationService notifications) { this.notifications = notifications; }

    @GetMapping
    public Page<NotificationResponse> list(@AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        return notifications.list(actor, page, size);
    }
    @GetMapping("/unread-count")
    public long unreadCount(@AuthenticationPrincipal AuthenticatedUser actor) { return notifications.unreadCount(actor); }
    @PostMapping("/{notificationId}/read")
    public NotificationResponse markRead(@AuthenticationPrincipal AuthenticatedUser actor,
                                         @PathVariable UUID notificationId) {
        return notifications.markRead(actor, notificationId);
    }
    @PostMapping("/read-all")
    public ResponseEntity<ReadAllNotificationsResponse> markAllRead(@AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.ok(new ReadAllNotificationsResponse(notifications.markAllRead(actor)));
    }
}
