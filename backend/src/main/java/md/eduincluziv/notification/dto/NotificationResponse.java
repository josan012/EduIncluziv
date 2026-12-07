package md.eduincluziv.notification.dto;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.notification.domain.NotificationType;

public record NotificationResponse(UUID id, NotificationType type, String title, String message,
                                   Instant createdAt, Instant readAt) { }
