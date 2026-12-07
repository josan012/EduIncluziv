package md.eduincluziv.educationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "progress_entries")
public class ProgressEntry {
    @Id private UUID id;
    @Column(name = "education_plan_id", nullable = false) private UUID educationPlanId;
    @Column(name = "objective_id", nullable = false) private UUID objectiveId;
    @Column(name = "author_user_id", nullable = false) private UUID authorUserId;
    @Column(name = "observed_on", nullable = false) private LocalDate observedOn;
    @Column(nullable = false, columnDefinition = "text") private String observation;
    @Column(name = "evidence_description", columnDefinition = "text") private String evidenceDescription;
    @Column(name = "recorded_at", nullable = false) private Instant recordedAt;

    protected ProgressEntry() { }

    public ProgressEntry(UUID educationPlanId, UUID objectiveId, UUID authorUserId,
                         LocalDate observedOn, String observation, String evidenceDescription, Instant recordedAt) {
        this.id = UUID.randomUUID();
        this.educationPlanId = educationPlanId;
        this.objectiveId = objectiveId;
        this.authorUserId = authorUserId;
        this.observedOn = observedOn;
        this.observation = observation.trim();
        this.evidenceDescription = evidenceDescription == null || evidenceDescription.isBlank()
                ? null : evidenceDescription.trim();
        this.recordedAt = recordedAt;
    }

    public UUID getId() { return id; }
    public UUID getEducationPlanId() { return educationPlanId; }
    public UUID getObjectiveId() { return objectiveId; }
    public UUID getAuthorUserId() { return authorUserId; }
    public LocalDate getObservedOn() { return observedOn; }
    public String getObservation() { return observation; }
    public String getEvidenceDescription() { return evidenceDescription; }
    public Instant getRecordedAt() { return recordedAt; }
}
