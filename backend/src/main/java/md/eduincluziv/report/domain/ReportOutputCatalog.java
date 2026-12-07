package md.eduincluziv.report.domain;

import java.util.Map;

/** Immutable process-wide metadata for the report artifact format. */
public enum ReportOutputCatalog {
    INSTANCE;

    private static final OutputFormat PDF = new OutputFormat("pdf", "application/pdf");
    private static final Map<ReportType, OutputFormat> FORMATS = Map.of(
            ReportType.PSYCHOLOGICAL, PDF,
            ReportType.PSYCHOPEDAGOGICAL, PDF,
            ReportType.SUPPORT_TEACHER, PDF,
            ReportType.INSTITUTIONAL, PDF);

    public OutputFormat formatFor(ReportType type) {
        OutputFormat format = FORMATS.get(type);
        if (format == null) {
            throw new IllegalArgumentException("Unsupported report output type.");
        }
        return format;
    }

    public record OutputFormat(String extension, String mediaType) { }
}
