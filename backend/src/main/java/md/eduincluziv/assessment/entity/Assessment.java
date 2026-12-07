package md.eduincluziv.assessment.entity;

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
import md.eduincluziv.assessment.domain.AssessmentType;
import md.eduincluziv.student.entity.Student;

@Entity
@Table(name = "assessments")
public class Assessment {

    @Id
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(name = "responsible_specialist_id", nullable = false)
    private UUID responsibleSpecialistId;

    @Enumerated(EnumType.STRING)
    @Column(name = "assessment_type", nullable = false, length = 32)
    private AssessmentType assessmentType;

    @Column(name = "assessment_date", nullable = false)
    private LocalDate assessmentDate;

    @Column(nullable = false, columnDefinition = "text")
    private String results;

    @Column(name = "professional_observations", nullable = false, columnDefinition = "text")
    private String professionalObservations;

    @Column(nullable = false, columnDefinition = "text")
    private String recommendations;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_assessment_id")
    private Assessment previousAssessment;

    @Column(name = "next_assessment_date")
    private LocalDate nextAssessmentDate;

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

    protected Assessment() {
    }

    public Assessment(Student student, UUID responsibleSpecialistId, AssessmentType assessmentType,
                      LocalDate assessmentDate, String results, String professionalObservations,
                      String recommendations, Assessment previousAssessment, LocalDate nextAssessmentDate,
                      Instant now) {
        this.id = UUID.randomUUID();
        this.student = student;
        this.responsibleSpecialistId = responsibleSpecialistId;
        this.updateContent(assessmentType, assessmentDate, results, professionalObservations,
                recommendations, previousAssessment, nextAssessmentDate, now);
        this.createdAt = now;
    }

    public void updateContent(AssessmentType assessmentType, LocalDate assessmentDate, String results,
                              String professionalObservations, String recommendations,
                              Assessment previousAssessment, LocalDate nextAssessmentDate, Instant now) {
        if (archivedAt != null) {
            throw new IllegalStateException("An archived assessment cannot be modified.");
        }
        this.assessmentType = assessmentType;
        this.assessmentDate = assessmentDate;
        this.results = results.trim();
        this.professionalObservations = professionalObservations.trim();
        this.recommendations = recommendations.trim();
        this.previousAssessment = previousAssessment;
        this.nextAssessmentDate = nextAssessmentDate;
        this.updatedAt = now;
    }

    public void archive(UUID actorId, Instant now) {
        if (archivedAt != null) {
            throw new IllegalStateException("The assessment is already archived.");
        }
        archivedAt = now;
        archivedByUserId = actorId;
        updatedAt = now;
    }

    public UUID getId() { return id; }
    public Student getStudent() { return student; }
    public UUID getResponsibleSpecialistId() { return responsibleSpecialistId; }
    public AssessmentType getAssessmentType() { return assessmentType; }
    public LocalDate getAssessmentDate() { return assessmentDate; }
    public String getResults() { return results; }
    public String getProfessionalObservations() { return professionalObservations; }
    public String getRecommendations() { return recommendations; }
    public Assessment getPreviousAssessment() { return previousAssessment; }
    public LocalDate getNextAssessmentDate() { return nextAssessmentDate; }
    public Instant getArchivedAt() { return archivedAt; }
    public UUID getArchivedByUserId() { return archivedByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
