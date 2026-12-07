package md.eduincluziv.report.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportType;

public record CreateReportRequest(@NotNull ReportType type, @NotNull ReportPeriod period,
                                 @NotNull LocalDate referenceDate,
                                 @Schema(description = "Legacy single-student scope; remains assignment-scoped.") UUID studentId,
                                 @Schema(description = "Aggregate report scope. An empty list includes every active student; a non-empty list is limited to those active students.")
                                 @Size(max = 100) List<@NotNull UUID> studentIds) {
    public CreateReportRequest(ReportType type, ReportPeriod period, LocalDate referenceDate, UUID studentId) {
        this(type, period, referenceDate, studentId, null);
    }
}
