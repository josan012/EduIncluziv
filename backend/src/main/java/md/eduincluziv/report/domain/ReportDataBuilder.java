package md.eduincluziv.report.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ReportDataBuilder {
    private String title;
    private ReportType type;
    private ReportPeriod period;
    private LocalDate startDate;
    private LocalDate endDate;
    private String academicYear;
    private UUID studentId;
    private final List<ReportSection> sections = new ArrayList<>();
    private ReportStatistics statistics;

    public ReportDataBuilder title(String value) { title = value; return this; }
    public ReportDataBuilder type(ReportType value) { type = value; return this; }
    public ReportDataBuilder period(ReportPeriod value) { period = value; return this; }
    public ReportDataBuilder interval(ReportInterval value) { startDate = value.startDate(); endDate = value.endDate(); academicYear = value.academicYear(); return this; }
    public ReportDataBuilder studentId(UUID value) { studentId = value; return this; }
    public ReportDataBuilder addSection(ReportSection value) { sections.add(value); return this; }
    public ReportDataBuilder statistics(ReportStatistics value) { statistics = value; return this; }
    public ReportData build() { return new ReportData(title, type, period, startDate, endDate, academicYear, studentId, sections, statistics); }
}
