package md.eduincluziv.appointment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.appointment.domain.AppointmentActivityType;
import md.eduincluziv.appointment.domain.AppointmentStatus;
import md.eduincluziv.student.entity.Student;

@Entity
@Table(name = "appointments")
public class Appointment {

    @Id
    private UUID id;

    @Column(name = "responsible_specialist_id", nullable = false)
    private UUID responsibleSpecialistId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recurrence_rule_id")
    private RecurrenceRule recurrenceRule;

    @Column(name = "occurrence_local_date")
    private LocalDate occurrenceLocalDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 40)
    private AppointmentActivityType activityType;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "time_zone_id", nullable = false, length = 64)
    private String timeZoneId;

    @Column(length = 200)
    private String location;

    @Column(columnDefinition = "text")
    private String observations;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AppointmentStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Appointment() {
    }

    public Appointment(UUID responsibleSpecialistId, Student student, RecurrenceRule recurrenceRule,
                       LocalDate occurrenceLocalDate, AppointmentActivityType activityType,
                       String title, Instant startsAt, Instant endsAt, String timeZoneId,
                       String location, String observations, Instant now) {
        this.id = UUID.randomUUID();
        this.responsibleSpecialistId = responsibleSpecialistId;
        this.student = student;
        this.recurrenceRule = recurrenceRule;
        this.occurrenceLocalDate = occurrenceLocalDate;
        this.status = AppointmentStatus.SCHEDULED;
        this.createdAt = now;
        this.updateDetails(student, occurrenceLocalDate, activityType, title, startsAt, endsAt,
                timeZoneId, location, observations, now);
    }

    public void updateDetails(Student student, LocalDate occurrenceLocalDate, AppointmentActivityType activityType,
                              String title, Instant startsAt, Instant endsAt, String timeZoneId,
                              String location, String observations, Instant now) {
        if (status == AppointmentStatus.CANCELLED) {
            throw new IllegalStateException("A cancelled appointment cannot be modified.");
        }
        this.student = student;
        this.occurrenceLocalDate = occurrenceLocalDate;
        this.activityType = activityType;
        this.title = title.trim();
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.timeZoneId = timeZoneId;
        this.location = trimToNull(location);
        this.observations = trimToNull(observations);
        this.updatedAt = now;
    }

    public void cancel(Instant now) {
        if (status == AppointmentStatus.CANCELLED) {
            throw new IllegalStateException("The appointment is already cancelled.");
        }
        status = AppointmentStatus.CANCELLED;
        updatedAt = now;
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public UUID getId() { return id; }
    public UUID getResponsibleSpecialistId() { return responsibleSpecialistId; }
    public Student getStudent() { return student; }
    public RecurrenceRule getRecurrenceRule() { return recurrenceRule; }
    public LocalDate getOccurrenceLocalDate() { return occurrenceLocalDate; }
    public AppointmentActivityType getActivityType() { return activityType; }
    public String getTitle() { return title; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public String getTimeZoneId() { return timeZoneId; }
    public String getLocation() { return location; }
    public String getObservations() { return observations; }
    public AppointmentStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
