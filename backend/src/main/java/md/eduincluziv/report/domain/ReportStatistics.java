package md.eduincluziv.report.domain;

public record ReportStatistics(long assessmentCount, long professionalSessionCount) {
    public ReportStatistics {
        if (assessmentCount < 0 || professionalSessionCount < 0)
            throw new IllegalArgumentException("Report counts cannot be negative.");
    }
}
