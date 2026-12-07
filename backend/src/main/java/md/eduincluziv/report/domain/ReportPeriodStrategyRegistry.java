package md.eduincluziv.report.domain;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public final class ReportPeriodStrategyRegistry {
    private final Map<ReportPeriod, ReportPeriodStrategy> strategies;
    public ReportPeriodStrategyRegistry(List<ReportPeriodStrategy> available) {
        EnumMap<ReportPeriod, ReportPeriodStrategy> registry = new EnumMap<>(ReportPeriod.class);
        for (ReportPeriodStrategy strategy : available) {
            if (registry.putIfAbsent(strategy.period(), strategy) != null)
                throw new IllegalStateException("Duplicate report period strategy: " + strategy.period());
        }
        for (ReportPeriod period : ReportPeriod.values()) {
            if (!registry.containsKey(period)) throw new IllegalStateException("Missing report period strategy: " + period);
        }
        strategies = Map.copyOf(registry);
    }
    public ReportInterval calculate(ReportPeriod period, java.time.LocalDate date) {
        ReportPeriodStrategy strategy = strategies.get(period);
        if (strategy == null) throw new IllegalArgumentException("Unsupported report period.");
        return strategy.calculate(date);
    }
}
