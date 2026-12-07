package md.eduincluziv.session.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import md.eduincluziv.session.domain.ActivityType;
import md.eduincluziv.session.domain.SessionType;

@Entity
@Table(name = "professional_sessions")
public class ProfessionalSession {

    @Id
    private UUID id;

    @Column(name = "responsible_specialist_id", nullable = false)
    private UUID responsibleSpecialistId;

    @Enumerated(EnumType.STRING)
    @Column(name = "session_type", nullable = false, length = 16)
    private SessionType sessionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 40)
    private ActivityType activityType;

    @Column(name = "session_date", nullable = false)
    private LocalDate sessionDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(length = 120)
    private String subject;

    @Column(name = "teacher_name", length = 160)
    private String teacherName;

    @Column(nullable = false, length = 300)
    private String topic;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "professional_observations", nullable = false, columnDefinition = "text")
    private String professionalObservations;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Column(name = "archived_by_user_id")
    private UUID archivedByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected ProfessionalSession() {
    }

    public ProfessionalSession(UUID responsibleSpecialistId, SessionType sessionType, ActivityType activityType,
                               LocalDate sessionDate, LocalTime startTime, int durationMinutes, String subject,
                               String teacherName, String topic, String description,
                               String professionalObservations, Instant now) {
        id = UUID.randomUUID();
        this.responsibleSpecialistId = responsibleSpecialistId;
        updateDetails(sessionType, activityType, sessionDate, startTime, durationMinutes, subject,
                teacherName, topic, description, professionalObservations, now);
        createdAt = now;
    }

    public void updateDetails(SessionType sessionType, ActivityType activityType, LocalDate sessionDate,
                              LocalTime startTime, int durationMinutes, String subject, String teacherName,
                              String topic, String description, String professionalObservations, Instant now) {
        if (archivedAt != null) {
            throw new IllegalStateException("An archived session cannot be modified.");
        }
        this.sessionType = sessionType;
        this.activityType = activityType;
        this.sessionDate = sessionDate;
        this.startTime = startTime;
        this.durationMinutes = durationMinutes;
        this.subject = trimToNull(subject);
        this.teacherName = trimToNull(teacherName);
        this.topic = topic.trim();
        this.description = description.trim();
        this.professionalObservations = professionalObservations.trim();
        this.updatedAt = now;
    }

    public void archive(UUID actorId, Instant now) {
        if (archivedAt != null) {
            throw new IllegalStateException("The session is already archived.");
        }
        archivedAt = now;
        archivedByUserId = actorId;
        updatedAt = now;
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public UUID getId() { return id; }
    public UUID getResponsibleSpecialistId() { return responsibleSpecialistId; }
    public SessionType getSessionType() { return sessionType; }
    public ActivityType getActivityType() { return activityType; }
    public LocalDate getSessionDate() { return sessionDate; }
    public LocalTime getStartTime() { return startTime; }
    public int getDurationMinutes() { return durationMinutes; }
    public String getSubject() { return subject; }
    public String getTeacherName() { return teacherName; }
    public String getTopic() { return topic; }
    public String getDescription() { return description; }
    public String getProfessionalObservations() { return professionalObservations; }
    public Instant getArchivedAt() { return archivedAt; }
    public UUID getArchivedByUserId() { return archivedByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
