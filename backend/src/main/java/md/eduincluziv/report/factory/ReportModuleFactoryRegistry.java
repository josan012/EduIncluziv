package md.eduincluziv.report.factory;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.report.domain.ReportType;
import org.springframework.stereotype.Component;

@Component
public final class ReportModuleFactoryRegistry {
    private final Map<ReportType, SpecialistModuleFactory> factories;
    private final Map<Role, DashboardRoleProfile> dashboardProfiles;
    public ReportModuleFactoryRegistry(List<SpecialistModuleFactory> available) {
        EnumMap<ReportType, SpecialistModuleFactory> map = new EnumMap<>(ReportType.class);
        EnumMap<Role, DashboardRoleProfile> profiles = new EnumMap<>(Role.class);
        for (var factory : available)
            if (map.putIfAbsent(factory.reportType(), factory) != null)
                throw new IllegalStateException("Duplicate report module factory: " + factory.reportType());
            else if (profiles.putIfAbsent(factory.dashboardRoleProfile().role(), factory.dashboardRoleProfile()) != null)
                throw new IllegalStateException("Duplicate dashboard role profile: " + factory.dashboardRoleProfile().role());
        for (var type : ReportType.values()) if (!map.containsKey(type))
            throw new IllegalStateException("Missing report module factory: " + type);
        factories = Map.copyOf(map);
        dashboardProfiles = Map.copyOf(profiles);
    }
    public ReportModuleBundle create(ReportType type) { return factories.get(type).createFamily(); }
    public DashboardRoleProfile dashboardProfile(Role role) {
        DashboardRoleProfile profile = dashboardProfiles.get(role);
        if (profile == null) throw new IllegalArgumentException("No professional dashboard family is configured for this role.");
        return profile;
    }
}
