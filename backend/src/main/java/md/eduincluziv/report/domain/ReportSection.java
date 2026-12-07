package md.eduincluziv.report.domain;

import java.util.List;

public record ReportSection(String title, List<String> lines, List<String> columns, List<List<String>> rows) {
    public ReportSection(String title, List<String> lines) {
        this(title, lines, List.of(), List.of());
    }

    public ReportSection {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Section title is required.");
        lines = List.copyOf(lines);
        List<String> copiedColumns = List.copyOf(columns);
        List<List<String>> copiedRows = rows.stream().map(List::copyOf).toList();
        if (!copiedColumns.isEmpty() && copiedRows.stream().anyMatch(row -> row.size() != copiedColumns.size())) {
            throw new IllegalArgumentException("Every table row must match the table column count.");
        }
        if (copiedColumns.isEmpty() && !copiedRows.isEmpty()) {
            throw new IllegalArgumentException("Table rows require column headings.");
        }
        columns = copiedColumns;
        rows = copiedRows;
    }

    public static ReportSection table(String title, List<String> columns, List<List<String>> rows) {
        return new ReportSection(title, List.of(), columns, rows);
    }

    public boolean isTable() { return !columns.isEmpty(); }
}
