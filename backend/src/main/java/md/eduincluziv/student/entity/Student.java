package md.eduincluziv.student.entity;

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
import java.util.Locale;
import java.util.UUID;
import md.eduincluziv.student.domain.StudentStatus;

@Entity
@Table(name = "students")
public class Student {

    @Id
    private UUID id;

    @Column(name = "registration_code", nullable = false, length = 64)
    private String registrationCode;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StudentStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_class_id")
    private SchoolClass schoolClass;

    @Column(name = "created_by_user_id", nullable = false)
    private UUID createdByUserId;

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

    protected Student() {
    }

    public Student(String registrationCode, String firstName, String lastName, LocalDate dateOfBirth,
                   StudentStatus status, SchoolClass schoolClass, UUID createdByUserId, Instant now) {
        this.id = UUID.randomUUID();
        this.registrationCode = normalizeRegistrationCode(registrationCode);
        this.firstName = normalizeName(firstName);
        this.lastName = normalizeName(lastName);
        this.dateOfBirth = dateOfBirth;
        this.status = status;
        this.schoolClass = schoolClass;
        this.createdByUserId = createdByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String firstName, String lastName, LocalDate dateOfBirth,
                       StudentStatus status, SchoolClass schoolClass, Instant now) {
        if (archivedAt != null) {
            throw new IllegalStateException("An archived student cannot be modified.");
        }
        this.firstName = normalizeName(firstName);
        this.lastName = normalizeName(lastName);
        this.dateOfBirth = dateOfBirth;
        this.status = status;
        this.schoolClass = schoolClass;
        this.updatedAt = now;
    }

    public void archive(UUID actorId, Instant now) {
        if (archivedAt != null) {
            throw new IllegalStateException("The student is already archived.");
        }
        archivedAt = now;
        archivedByUserId = actorId;
        updatedAt = now;
    }

    private static String normalizeName(String value) {
        return value.trim();
    }

    public static String normalizeRegistrationCode(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    public UUID getId() { return id; }
    public String getRegistrationCode() { return registrationCode; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public StudentStatus getStatus() { return status; }
    public SchoolClass getSchoolClass() { return schoolClass; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public Instant getArchivedAt() { return archivedAt; }
    public UUID getArchivedByUserId() { return archivedByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
