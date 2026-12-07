package md.eduincluziv.report.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportStatus;
import md.eduincluziv.report.domain.ReportType;

@Entity
@Table(name = "reports")
public class ReportRecord {
    @Id private UUID id;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ReportType type;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private ReportPeriod period;
    @Column(name = "start_date", nullable = false) private LocalDate startDate;
    @Column(name = "end_date", nullable = false) private LocalDate endDate;
    @Column(name = "academic_year", nullable = false, length = 9) private String academicYear;
    @Column(name = "student_id") private UUID studentId;
    @Column(name = "generated_by_user_id", nullable = false) private UUID generatedByUserId;
    @Column(name = "generated_at", nullable = false) private Instant generatedAt;
    @Column(name = "artifact_storage_key", nullable = false, unique = true, length = 36) private String artifactStorageKey;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private ReportStatus status;
    @Column(name = "archived_at") private Instant archivedAt;

    protected ReportRecord() { }
    public ReportRecord(ReportType type, ReportPeriod period, LocalDate startDate, LocalDate endDate,
                        String academicYear, UUID studentId, UUID generatedByUserId, Instant generatedAt,
                        String artifactStorageKey) {
        this.id = UUID.randomUUID(); this.type = type; this.period = period; this.startDate = startDate;
        this.endDate = endDate; this.academicYear = academicYear; this.studentId = studentId;
        this.generatedByUserId = generatedByUserId; this.generatedAt = generatedAt;
        this.artifactStorageKey = artifactStorageKey; this.status = ReportStatus.READY;
    }
    public void archive(Instant now) {
        if (status != ReportStatus.READY) throw new IllegalStateException("Report is not active.");
        status = ReportStatus.ARCHIVED; archivedAt = now;
    }
    public UUID getId() { return id; }
    public ReportType getType() { return type; }
    public ReportPeriod getPeriod() { return period; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getAcademicYear() { return academicYear; }
    public UUID getStudentId() { return studentId; }
    public UUID getGeneratedByUserId() { return generatedByUserId; }
    public Instant getGeneratedAt() { return generatedAt; }
    public String getArtifactStorageKey() { return artifactStorageKey; }
    public ReportStatus getStatus() { return status; }
    public Instant getArchivedAt() { return archivedAt; }
}
