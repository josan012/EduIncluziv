package md.eduincluziv.architecture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

final class ArchitectureRatchet {
    static final List<String> RULE_IDS = List.of(
            "ARCH-01", "ARCH-02", "ARCH-03", "ARCH-04", "ARCH-05", "ARCH-06", "ARCH-07", "ARCH-08", "ARCH-09",
            "ARCH-10");

    private ArchitectureRatchet() {
    }

    static Result compare(List<ArchitectureViolation> current, List<ArchitectureBaselineEntry> baseline) {
        Map<String, ArchitectureViolation> currentById = current.stream().collect(Collectors.toMap(
                ArchitectureViolation::id,
                violation -> violation,
                (first, ignored) -> first,
                LinkedHashMap::new));
        Map<String, ArchitectureBaselineEntry> baselineById = baseline.stream().collect(Collectors.toMap(
                ArchitectureBaselineEntry::id,
                entry -> entry,
                (first, ignored) -> first,
                LinkedHashMap::new));

        List<ArchitectureViolation> unexpected = current.stream()
                .filter(violation -> !baselineById.containsKey(violation.id()))
                .sorted(Comparator.comparing(ArchitectureViolation::id))
                .toList();
        List<ArchitectureBaselineEntry> obsolete = baseline.stream()
                .filter(entry -> !currentById.containsKey(entry.id()))
                .sorted(Comparator.comparing(ArchitectureBaselineEntry::id))
                .toList();
        List<String> metadataMismatches = new ArrayList<>();
        for (ArchitectureBaselineEntry entry : baseline) {
            ArchitectureViolation violation = currentById.get(entry.id());
            if (violation == null) continue;
            if (!entry.ruleId().equals(violation.ruleId())
                    || !entry.source().equals(violation.source())
                    || !entry.target().equals(violation.target())
                    || !entry.description().equals(violation.description())
                    || !entry.owningModule().equals(violation.owningModule())
                    || !entry.migrationGroup().equals(violation.migrationGroup())
                    || !entry.removalCondition().equals(violation.removalCondition())) {
                metadataMismatches.add(entry.id());
            }
        }
        return new Result(current, baseline, unexpected, obsolete, metadataMismatches);
    }

    record RuleCount(int currentViolations, int baselineEntries, int unexpectedViolations, String status) {
    }

    record Result(
            List<ArchitectureViolation> current,
            List<ArchitectureBaselineEntry> baseline,
            List<ArchitectureViolation> unexpected,
            List<ArchitectureBaselineEntry> obsolete,
            List<String> metadataMismatches) {

        Result {
            current = List.copyOf(current);
            baseline = List.copyOf(baseline);
            unexpected = List.copyOf(unexpected);
            obsolete = List.copyOf(obsolete);
            metadataMismatches = List.copyOf(metadataMismatches);
        }

        boolean passed() {
            return unexpected.isEmpty() && obsolete.isEmpty() && metadataMismatches.isEmpty();
        }

        String overallStatus() {
            if (!passed()) return "FAIL";
            return current.isEmpty() && baseline.isEmpty() ? "PASS_STRICT" : "PASS_WITH_TEMPORARY_BASELINE";
        }

        Map<String, RuleCount> ruleCounts() {
            Map<String, RuleCount> result = new TreeMap<>();
            for (String ruleId : RULE_IDS) {
                int currentCount = (int) current.stream().filter(v -> v.ruleId().equals(ruleId)).count();
                int baselineCount = (int) baseline.stream().filter(v -> v.ruleId().equals(ruleId)).count();
                int unexpectedCount = (int) unexpected.stream().filter(v -> v.ruleId().equals(ruleId)).count();
                String status = unexpectedCount > 0 || obsolete.stream().anyMatch(v -> v.ruleId().equals(ruleId))
                        || metadataMismatches.stream().anyMatch(id -> id.startsWith(ruleId + "|"))
                        ? "FAIL"
                        : currentCount == 0 && baselineCount == 0 ? "PASS_STRICT" : "PASS_WITH_TEMPORARY_BASELINE";
                result.put(ruleId, new RuleCount(currentCount, baselineCount, unexpectedCount, status));
            }
            return result;
        }

        String diagnostic() {
            StringBuilder message = new StringBuilder("Architecture ratchet status: ").append(overallStatus());
            for (Map.Entry<String, RuleCount> item : ruleCounts().entrySet()) {
                RuleCount count = item.getValue();
                message.append(System.lineSeparator()).append(item.getKey())
                        .append(": current=").append(count.currentViolations())
                        .append(", temporaryBaseline=").append(count.baselineEntries())
                        .append(", unexpected=").append(count.unexpectedViolations())
                        .append(", status=").append(count.status());
            }
            if (!unexpected.isEmpty()) {
                message.append(System.lineSeparator()).append("Unexpected violation IDs:")
                        .append(System.lineSeparator()).append(unexpected.stream()
                                .map(ArchitectureViolation::id).collect(Collectors.joining(System.lineSeparator())));
            }
            if (!obsolete.isEmpty()) {
                message.append(System.lineSeparator()).append("Obsolete baseline IDs (remove resolved entries):")
                        .append(System.lineSeparator()).append(obsolete.stream()
                                .map(ArchitectureBaselineEntry::id).collect(Collectors.joining(System.lineSeparator())));
            }
            if (!metadataMismatches.isEmpty()) {
                message.append(System.lineSeparator()).append("Baseline metadata mismatches:")
                        .append(System.lineSeparator()).append(String.join(System.lineSeparator(), metadataMismatches));
            }
            return message.toString();
        }
    }
}
