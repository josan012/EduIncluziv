package md.eduincluziv.notification.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.notification.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    Page<Notification> findAllByRecipientUserIdOrderByCreatedAtDescIdDesc(UUID recipientUserId, Pageable pageable);
    Optional<Notification> findByIdAndRecipientUserId(UUID id, UUID recipientUserId);
    long countByRecipientUserIdAndReadAtIsNull(UUID recipientUserId);
    boolean existsBySourceEventKey(String sourceEventKey);
    @Modifying
    @Query("update Notification notification set notification.readAt = :readAt "
            + "where notification.recipientUserId = :recipientId and notification.readAt is null")
    int markAllRead(@Param("recipientId") UUID recipientId, @Param("readAt") Instant readAt);

    @Modifying
    @Query(value = "insert into notifications (id, recipient_user_id, notification_type, title, message, source_event_key, created_at) "
            + "values (:id, :recipient, :type, :title, :message, :eventKey, :createdAt) "
            + "on conflict (source_event_key) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("recipient") UUID recipient,
                       @Param("type") String type, @Param("title") String title,
                       @Param("message") String message, @Param("eventKey") String eventKey,
                       @Param("createdAt") Instant createdAt);
}
