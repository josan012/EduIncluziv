package md.eduincluziv.student.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "student_specialist_assignments")
public class StudentSpecialistAssignment {

    @Id
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(name = "specialist_user_id", nullable = false)
    private UUID specialistUserId;

    @Column(name = "assigned_by_user_id", nullable = false)
    private UUID assignedByUserId;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_by_user_id")
    private UUID revokedByUserId;

    protected StudentSpecialistAssignment() {
    }

    public StudentSpecialistAssignment(Student student, UUID specialistUserId, UUID assignedByUserId, Instant now) {
        this.id = UUID.randomUUID();
        this.student = student;
        this.specialistUserId = specialistUserId;
        this.assignedByUserId = assignedByUserId;
        this.assignedAt = now;
    }

    public void revoke(UUID actorId, Instant now) {
        if (revokedAt != null) {
            throw new IllegalStateException("The specialist assignment is already revoked.");
        }
        revokedAt = now;
        revokedByUserId = actorId;
    }

    public UUID getId() { return id; }
    public Student getStudent() { return student; }
    public UUID getSpecialistUserId() { return specialistUserId; }
    public UUID getAssignedByUserId() { return assignedByUserId; }
    public Instant getAssignedAt() { return assignedAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public UUID getRevokedByUserId() { return revokedByUserId; }
}
