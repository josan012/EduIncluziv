package md.eduincluziv.report.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import io.swagger.v3.oas.annotations.media.Schema;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportStatus;
import md.eduincluziv.report.domain.ReportType;

public record ReportMetadataResponse(UUID id, ReportType type, ReportPeriod period, LocalDate startDate,
        LocalDate endDate, String academicYear,
        @Schema(nullable = true, description = "Null for an aggregate report covering multiple students.") UUID studentId,
        UUID generatedByUserId,
        Instant generatedAt, ReportStatus status) { }
