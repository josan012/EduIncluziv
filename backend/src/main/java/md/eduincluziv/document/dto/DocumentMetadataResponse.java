package md.eduincluziv.document.dto;

import java.time.Instant;
import java.util.UUID;
import md.eduincluziv.document.domain.DocumentCategory;
import md.eduincluziv.document.domain.DocumentStatus;
import md.eduincluziv.document.domain.DocumentScanStatus;

public record DocumentMetadataResponse(UUID id, String originalFilename, String mediaType, long fileSize,
                                       DocumentCategory category, UUID studentId, UUID uploadedByUserId,
                                       String sha256, DocumentStatus status, DocumentScanStatus scanStatus,
                                       Instant createdAt, Instant archivedAt) { }
