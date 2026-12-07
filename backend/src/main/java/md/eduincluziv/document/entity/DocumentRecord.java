package md.eduincluziv.document.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.document.domain.DocumentCategory;
import md.eduincluziv.document.domain.DocumentStatus;
import md.eduincluziv.document.domain.DocumentScanStatus;

@Entity
@Table(name = "documents")
public class DocumentRecord {
    @Id private UUID id;
    @Column(name = "storage_key", nullable = false, unique = true, length = 80) private String storageKey;
    @Column(name = "original_filename", nullable = false, length = 255) private String originalFilename;
    @Column(name = "media_type", nullable = false, length = 100) private String mediaType;
    @Column(name = "file_size", nullable = false) private long fileSize;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private DocumentCategory category;
    @Column(name = "student_id", nullable = false) private UUID studentId;
    @Column(name = "uploaded_by_user_id", nullable = false) private UUID uploadedByUserId;
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "sha256", nullable = false, length = 64, columnDefinition = "char(64)") private String sha256;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) private DocumentStatus status;
    @Enumerated(EnumType.STRING) @Column(name = "scan_status", nullable = false, length = 20)
    private DocumentScanStatus scanStatus = DocumentScanStatus.NOT_SCANNED;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "archived_at") private Instant archivedAt;

    protected DocumentRecord() { }

    public DocumentRecord(String storageKey, String originalFilename, String mediaType, long fileSize,
                          DocumentCategory category, UUID studentId, UUID uploadedByUserId,
                          String sha256, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.storageKey = storageKey;
        this.originalFilename = originalFilename;
        this.mediaType = mediaType;
        this.fileSize = fileSize;
        this.category = category;
        this.studentId = studentId;
        this.uploadedByUserId = uploadedByUserId;
        this.sha256 = sha256;
        this.createdAt = createdAt;
        this.status = DocumentStatus.QUARANTINED;
    }

    public void archive(Instant now) {
        if (status != DocumentStatus.AVAILABLE && status != DocumentStatus.QUARANTINED) {
            throw new IllegalStateException("Document cannot be archived in its current state.");
        }
        status = DocumentStatus.ARCHIVED;
        archivedAt = now;
    }

    public void manuallyRelease() {
        if (status != DocumentStatus.QUARANTINED || scanStatus != DocumentScanStatus.NOT_SCANNED) {
            throw new IllegalStateException("Only an unscanned quarantined document can be manually released.");
        }
        scanStatus = DocumentScanStatus.CLEAN;
        status = DocumentStatus.AVAILABLE;
    }

    public void markStorageMissing() {
        if (status == DocumentStatus.AVAILABLE || status == DocumentStatus.QUARANTINED) {
            status = DocumentStatus.STORAGE_MISSING;
        }
    }

    public UUID getId() { return id; }
    public String getStorageKey() { return storageKey; }
    public String getOriginalFilename() { return originalFilename; }
    public String getMediaType() { return mediaType; }
    public long getFileSize() { return fileSize; }
    public DocumentCategory getCategory() { return category; }
    public UUID getStudentId() { return studentId; }
    public UUID getUploadedByUserId() { return uploadedByUserId; }
    public String getSha256() { return sha256; }
    public DocumentStatus getStatus() { return status; }
    public DocumentScanStatus getScanStatus() { return scanStatus; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getArchivedAt() { return archivedAt; }
}
