package md.eduincluziv.report.factory;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import md.eduincluziv.report.domain.ReportType;
import org.springframework.stereotype.Component;

@Component
public final class ReportCreatorRegistry {
    private final Map<ReportType, ReportCreator> creators;
    public ReportCreatorRegistry(List<ReportCreator> available) {
        EnumMap<ReportType, ReportCreator> map = new EnumMap<>(ReportType.class);
        for (var creator : available)
            if (map.putIfAbsent(creator.reportType(), creator) != null)
                throw new IllegalStateException("Duplicate report creator: " + creator.reportType());
        for (var type : ReportType.values()) if (!map.containsKey(type))
            throw new IllegalStateException("Missing report creator: " + type);
        creators = Map.copyOf(map);
    }
    public ReportCreator get(ReportType type) { return creators.get(type); }
}
