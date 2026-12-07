package md.eduincluziv.student.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "school_classes")
public class SchoolClass {

    @Id
    private UUID id;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(name = "academic_year", nullable = false, length = 20)
    private String academicYear;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected SchoolClass() {
    }

    public SchoolClass(String name, String academicYear, Instant now) {
        this.id = UUID.randomUUID();
        this.name = normalize(name);
        this.academicYear = normalize(academicYear);
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String name, String academicYear, Instant now) {
        if (archivedAt != null) {
            throw new IllegalStateException("An archived class cannot be modified.");
        }
        this.name = normalize(name);
        this.academicYear = normalize(academicYear);
        this.updatedAt = now;
    }

    public void archive(Instant now) {
        if (archivedAt != null) {
            throw new IllegalStateException("The class is already archived.");
        }
        archivedAt = now;
        updatedAt = now;
    }

    private static String normalize(String value) {
        return value.trim();
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getAcademicYear() { return academicYear; }
    public Instant getArchivedAt() { return archivedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
