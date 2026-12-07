package md.eduincluziv.notification.event;

import md.eduincluziv.notification.domain.NotificationType;
import md.eduincluziv.notification.service.NotificationService;
import md.eduincluziv.report.event.ReportGeneratedEvent;
import md.eduincluziv.user.event.UserReactivatedEvent;
import md.eduincluziv.user.event.UserRoleChangedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public final class InAppNotificationObserver {
    private static final Logger LOGGER = LoggerFactory.getLogger(InAppNotificationObserver.class);
    private final NotificationService notifications;

    public InAppNotificationObserver(NotificationService notifications) { this.notifications = notifications; }

    @EventListener
    public void onRoleChanged(UserRoleChangedEvent event) {
        deliver(event.targetUserId(), NotificationType.ACCESS_ROLE_CHANGED, "Account access updated",
                "Your account access role was updated.", "user-role:" + event.eventId());
    }

    @EventListener
    public void onAccountReactivated(UserReactivatedEvent event) {
        deliver(event.targetUserId(), NotificationType.ACCOUNT_REACTIVATED, "Account reactivated",
                "Your account is active again.", "user-reactivated:" + event.eventId());
    }

    @EventListener
    public void onReportGenerated(ReportGeneratedEvent event) {
        deliver(event.generatedByUserId(), NotificationType.REPORT_READY, "Report ready",
                "A report you requested is ready for retrieval.", "report-ready:" + event.reportId());
    }

    private void deliver(java.util.UUID recipient, NotificationType type, String title, String message, String key) {
        try { notifications.createFromEvent(recipient, type, title, message, key); }
        catch (RuntimeException failure) {
            LOGGER.warn("In-app notification delivery failed; exceptionType={}", failure.getClass().getSimpleName());
        }
    }
}
