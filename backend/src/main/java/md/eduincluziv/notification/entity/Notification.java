package md.eduincluziv.notification.entity;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import md.eduincluziv.notification.domain.NotificationType;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id private UUID id;
    @Column(name = "recipient_user_id", nullable = false) private UUID recipientUserId;
    @Enumerated(EnumType.STRING) @Column(name = "notification_type", nullable = false, length = 40)
    private NotificationType type;
    @Column(nullable = false, length = 160) private String title;
    @Column(nullable = false, length = 500) private String message;
    @Column(name = "source_event_key", nullable = false, unique = true, length = 160) private String sourceEventKey;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "read_at") private Instant readAt;
    @Version private long version;

    protected Notification() { }
    public Notification(UUID recipientUserId, NotificationType type, String title, String message,
                        String sourceEventKey, Instant createdAt) {
        this.id = UUID.randomUUID(); this.recipientUserId = recipientUserId; this.type = type;
        this.title = title; this.message = message; this.sourceEventKey = sourceEventKey; this.createdAt = createdAt;
    }
    public void markRead(Instant now) { if (readAt == null) readAt = now; }
    public UUID getId() { return id; }
    public UUID getRecipientUserId() { return recipientUserId; }
    public NotificationType getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
    public long getVersion() { return version; }
}
