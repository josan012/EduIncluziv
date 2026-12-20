package md.eduincluziv.architecture;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class ArchitectureBaseline {
    private static final String RESOURCE = "/architecture/temporary-baseline.tsv";
    private static final String HEADER = String.join("\t",
            "id", "rule_id", "source_class", "target_class_or_package_or_table", "specific_violation",
            "source_evidence", "owning_module", "migration_group", "required_removal_condition");

    private ArchitectureBaseline() {
    }

    static List<ArchitectureBaselineEntry> load() throws IOException {
        InputStream stream = ArchitectureBaseline.class.getResourceAsStream(RESOURCE);
        if (stream == null) throw new IOException("Architecture baseline resource is missing: " + RESOURCE);

        List<ArchitectureBaselineEntry> entries = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (!HEADER.equals(header)) throw new IOException("Architecture baseline header does not match its schema.");
            String line;
            int lineNumber = 1;
            Set<String> ids = new HashSet<>();
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] values = line.split("\t", -1);
                if (values.length != 9) {
                    throw new IOException("Architecture baseline row " + lineNumber + " has " + values.length
                            + " columns; exactly 9 are required.");
                }
                ArchitectureBaselineEntry entry;
                try {
                    entry = new ArchitectureBaselineEntry(
                            values[0], values[1], values[2], values[3], values[4], values[5],
                            values[6], values[7], values[8]);
                } catch (IllegalArgumentException exception) {
                    throw new IOException("Architecture baseline row " + lineNumber + " is incomplete.", exception);
                }
                if (!ids.add(entry.id())) throw new IOException("Duplicate architecture baseline id: " + entry.id());
                if (!entry.id().startsWith(entry.ruleId() + "|")) {
                    throw new IOException("Baseline identifier is not rule-specific: " + entry.id());
                }
                entries.add(entry);
            }
        }
        return List.copyOf(entries);
    }

    static String header() {
        return HEADER;
    }
}
