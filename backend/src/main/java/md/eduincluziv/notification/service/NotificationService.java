package md.eduincluziv.notification.service;

import java.time.Clock;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.notification.domain.NotificationType;
import md.eduincluziv.notification.dto.NotificationResponse;
import md.eduincluziv.notification.entity.Notification;
import md.eduincluziv.notification.repository.NotificationRepository;
import md.eduincluziv.security.AuthenticatedUser;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<Role> ACTIVE_ROLES = Set.copyOf(EnumSet.allOf(Role.class));
    private final NotificationRepository notifications;
    private final UserAccessService access;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, UserAccessService access, Clock clock) {
        this.notifications = notifications; this.access = access; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> list(AuthenticatedUser actor, int page, int size) {
        requireActive(actor);
        validatePage(page, size);
        return notifications.findAllByRecipientUserIdOrderByCreatedAtDescIdDesc(actor.id(), PageRequest.of(page, size))
                .map(NotificationService::toResponse);
    }

    @Transactional
    public NotificationResponse markRead(AuthenticatedUser actor, UUID notificationId) {
        requireActive(actor);
        Notification notification = notifications.findByIdAndRecipientUserId(notificationId, actor.id())
                .orElseThrow(this::notFound);
        notification.markRead(clock.instant());
        return toResponse(notification);
    }

    @Transactional
    public int markAllRead(AuthenticatedUser actor) {
        requireActive(actor);
        return notifications.markAllRead(actor.id(), clock.instant());
    }

    @Transactional(readOnly = true)
    public long unreadCount(AuthenticatedUser actor) {
        requireActive(actor);
        return notifications.countByRecipientUserIdAndReadAtIsNull(actor.id());
    }

    /** Internal observer entry point; event keys prevent duplicate notifications on repeated local delivery. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createFromEvent(UUID recipientId, NotificationType type, String title, String message, String eventKey) {
        if (recipientId == null || type == null || title == null || message == null || eventKey == null) return;
        notifications.insertIfAbsent(UUID.randomUUID(), recipientId, type.name(), title, message, eventKey, clock.instant());
    }

    private void requireActive(AuthenticatedUser actor) {
        if (actor == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED", "Authentication is required.");
        access.requireActiveRole(actor.id(), ACTIVE_ROLES);
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE)
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Pagination values are invalid.");
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", "The notification was not found.");
    }

    private static NotificationResponse toResponse(Notification item) {
        return new NotificationResponse(item.getId(), item.getType(), item.getTitle(), item.getMessage(),
                item.getCreatedAt(), item.getReadAt());
    }
}
