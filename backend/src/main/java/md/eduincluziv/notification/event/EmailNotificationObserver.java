package md.eduincluziv.notification.event;

import md.eduincluziv.notification.EmailGateway;
import md.eduincluziv.user.event.UserReactivatedEvent;
import md.eduincluziv.user.event.UserRoleChangedEvent;
import md.eduincluziv.user.event.UserSuspendedEvent;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public final class EmailNotificationObserver {
    private static final Logger LOGGER = LoggerFactory.getLogger(EmailNotificationObserver.class);
    private final UserAccountRepository users;
    private final EmailGateway email;

    public EmailNotificationObserver(UserAccountRepository users, EmailGateway email) {
        this.users = users; this.email = email;
    }

    @EventListener public void onRoleChanged(UserRoleChangedEvent event) {
        send(event.targetUserId(), "Your EduIncluziv account access changed",
                "An administrator updated your account access. Sign in to review your account.");
    }
    @EventListener public void onSuspended(UserSuspendedEvent event) {
        send(event.targetUserId(), "EduIncluziv account status changed",
                "Access to your account has been suspended. Contact an administrator for assistance.");
    }
    @EventListener public void onReactivated(UserReactivatedEvent event) {
        send(event.targetUserId(), "EduIncluziv account reactivated",
                "Your account is active again. You may sign in.");
    }

    private void send(java.util.UUID userId, String subject, String body) {
        try {
            users.findById(userId).ifPresent(user -> email.send(user.getEmail(), subject, body));
        } catch (RuntimeException failure) {
            LOGGER.warn("Secondary email notification failed; exceptionType={}", failure.getClass().getSimpleName());
        }
    }
}
