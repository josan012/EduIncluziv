package md.eduincluziv.appointment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import md.eduincluziv.appointment.domain.RecurrenceFrequency;

@Entity
@Table(name = "recurrence_rules")
public class RecurrenceRule {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RecurrenceFrequency frequency;

    @Column(name = "day_of_week", nullable = false)
    private int dayOfWeek;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "local_start_time", nullable = false)
    private LocalTime localStartTime;

    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds;

    @Column(name = "time_zone_id", nullable = false, length = 64)
    private String timeZoneId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RecurrenceRule() {
    }

    public RecurrenceRule(LocalDate startDate, LocalDate endDate, LocalTime localStartTime,
                          int durationSeconds, String timeZoneId, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.frequency = RecurrenceFrequency.WEEKLY;
        this.dayOfWeek = startDate.getDayOfWeek().getValue();
        this.startDate = startDate;
        this.endDate = endDate;
        this.localStartTime = localStartTime;
        this.durationSeconds = durationSeconds;
        this.timeZoneId = timeZoneId;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public RecurrenceFrequency getFrequency() { return frequency; }
    public DayOfWeek getDayOfWeek() { return DayOfWeek.of(dayOfWeek); }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public LocalTime getLocalStartTime() { return localStartTime; }
    public int getDurationSeconds() { return durationSeconds; }
    public String getTimeZoneId() { return timeZoneId; }
    public Instant getCreatedAt() { return createdAt; }
}
