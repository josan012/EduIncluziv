package md.eduincluziv.regulation.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import md.eduincluziv.regulation.domain.RegulationCategory;
import md.eduincluziv.regulation.domain.RegulationStatus;
import md.eduincluziv.user.domain.Role;

@Entity
@Table(name = "regulations")
public class Regulation {
    @Id private UUID id;
    @Column(nullable = false, length = 200) private String title;
    @Column(nullable = false, length = 2000) private String description;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private RegulationCategory category;
    @Column(name = "storage_key", nullable = false, unique = true, length = 36) private String storageKey;
    @Column(name = "original_filename", nullable = false, length = 255) private String originalFilename;
    @Column(name = "media_type", nullable = false, length = 100) private String mediaType;
    @Column(name = "file_size", nullable = false) private long fileSize;
    @Column(name = "sha256", nullable = false, length = 64) private String sha256;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private RegulationStatus status;
    @Column(name = "effective_from") private LocalDate effectiveFrom;
    @Column(name = "effective_to") private LocalDate effectiveTo;
    @Column(name = "created_by_user_id", nullable = false) private UUID createdByUserId;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "archived_at") private Instant archivedAt;
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "regulation_visible_roles", joinColumns = @JoinColumn(name = "regulation_id"))
    @Enumerated(EnumType.STRING) @Column(name = "role", nullable = false, length = 32)
    private Set<Role> visibleRoles = new HashSet<>();
    @Version private long version;

    protected Regulation() { }
    public Regulation(String title, String description, RegulationCategory category, String storageKey,
                      String originalFilename, String mediaType, long fileSize, String sha256,
                      LocalDate effectiveFrom, LocalDate effectiveTo, UUID createdByUserId,
                      Set<Role> visibleRoles, Instant now) {
        this.id = UUID.randomUUID(); this.title = title.trim(); this.description = description;
        this.category = category; this.storageKey = storageKey; this.originalFilename = originalFilename;
        this.mediaType = mediaType; this.fileSize = fileSize; this.sha256 = sha256;
        this.effectiveFrom = effectiveFrom; this.effectiveTo = effectiveTo; this.createdByUserId = createdByUserId;
        this.visibleRoles = new HashSet<>(visibleRoles == null ? Set.of() : visibleRoles);
        this.status = RegulationStatus.ACTIVE; this.createdAt = now; this.updatedAt = now;
    }
    public void updateMetadata(String title, String description, RegulationCategory category,
                               LocalDate effectiveFrom, LocalDate effectiveTo, Set<Role> visibleRoles, Instant now) {
        if (status != RegulationStatus.ACTIVE) throw new IllegalStateException("Archived regulations are read-only.");
        this.title = title.trim(); this.description = description; this.category = category;
        this.effectiveFrom = effectiveFrom; this.effectiveTo = effectiveTo;
        this.visibleRoles.clear(); this.visibleRoles.addAll(visibleRoles == null ? Set.of() : visibleRoles);
        this.updatedAt = now;
    }
    public void archive(Instant now) {
        if (status != RegulationStatus.ACTIVE) throw new IllegalStateException("Regulation is already archived.");
        status = RegulationStatus.ARCHIVED; archivedAt = now; updatedAt = now;
    }
    public UUID getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public RegulationCategory getCategory() { return category; }
    public String getStorageKey() { return storageKey; }
    public String getOriginalFilename() { return originalFilename; }
    public String getMediaType() { return mediaType; }
    public long getFileSize() { return fileSize; }
    public String getSha256() { return sha256; }
    public RegulationStatus getStatus() { return status; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getArchivedAt() { return archivedAt; }
    public Set<Role> getVisibleRoles() { return Set.copyOf(visibleRoles); }
    public long getVersion() { return version; }
}
