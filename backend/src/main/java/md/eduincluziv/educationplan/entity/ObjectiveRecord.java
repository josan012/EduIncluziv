package md.eduincluziv.educationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.educationplan.domain.ObjectiveKind;

@Entity
@Table(name = "objectives")
public class ObjectiveRecord {
    @Id private UUID id;
    @Column(name = "education_plan_id", nullable = false) private UUID educationPlanId;
    @Column(name = "parent_objective_id") private UUID parentObjectiveId;
    @Enumerated(EnumType.STRING)
    @Column(name = "component_type", nullable = false, length = 16)
    private ObjectiveKind componentType;
    @Column(nullable = false, length = 200) private String title;
    @Column(nullable = false, columnDefinition = "text") private String description;
    @Column(name = "display_order", nullable = false) private int displayOrder;
    @Column(name = "due_date") private LocalDate dueDate;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Version @Column(nullable = false) private long version;

    protected ObjectiveRecord() { }

    public ObjectiveRecord(UUID educationPlanId, UUID parentObjectiveId, ObjectiveKind componentType,
                           String title, String description, int displayOrder, LocalDate dueDate, Instant now) {
        this.id = UUID.randomUUID();
        this.educationPlanId = educationPlanId;
        this.parentObjectiveId = parentObjectiveId;
        this.componentType = componentType;
        this.createdAt = now;
        update(title, description, displayOrder, dueDate, now);
    }

    public void update(String title, String description, int displayOrder, LocalDate dueDate, Instant now) {
        this.title = title.trim();
        this.description = description == null ? "" : description.trim();
        this.displayOrder = displayOrder;
        this.dueDate = dueDate;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getEducationPlanId() { return educationPlanId; }
    public UUID getParentObjectiveId() { return parentObjectiveId; }
    public ObjectiveKind getComponentType() { return componentType; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public int getDisplayOrder() { return displayOrder; }
    public LocalDate getDueDate() { return dueDate; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
