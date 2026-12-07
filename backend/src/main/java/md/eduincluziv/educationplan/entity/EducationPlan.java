package md.eduincluziv.educationplan.entity;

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
import md.eduincluziv.educationplan.domain.EducationPlanStatus;
import md.eduincluziv.educationplan.domain.EducationPlanType;
import md.eduincluziv.student.entity.Student;

@Entity
@Table(name = "education_plans")
public class EducationPlan {

    @Id
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(name = "responsible_specialist_id", nullable = false)
    private UUID responsibleSpecialistId;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_type", nullable = false, length = 40)
    private EducationPlanType planType;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "academic_year", nullable = false, length = 9)
    private String academicYear;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private EducationPlanStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected EducationPlan() { }

    public EducationPlan(Student student, UUID responsibleSpecialistId, EducationPlanType planType,
                         String title, String description, String academicYear,
                         LocalDate startDate, LocalDate endDate, Instant now) {
        this.id = UUID.randomUUID();
        this.student = student;
        this.responsibleSpecialistId = responsibleSpecialistId;
        this.planType = planType;
        this.status = EducationPlanStatus.DRAFT;
        this.createdAt = now;
        updateDetails(planType, title, description, academicYear, startDate, endDate, now);
    }

    public void updateDetails(EducationPlanType planType, String title, String description, String academicYear,
                              LocalDate startDate, LocalDate endDate, Instant now) {
        this.planType = planType;
        this.title = title.trim();
        this.description = description == null ? "" : description.trim();
        this.academicYear = academicYear;
        this.startDate = startDate;
        this.endDate = endDate;
        this.updatedAt = now;
    }

    public void transitionTo(EducationPlanStatus nextStatus, Instant now) {
        status = nextStatus;
        updatedAt = now;
    }

    public UUID getId() { return id; }
    public Student getStudent() { return student; }
    public UUID getResponsibleSpecialistId() { return responsibleSpecialistId; }
    public EducationPlanType getPlanType() { return planType; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getAcademicYear() { return academicYear; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public EducationPlanStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
