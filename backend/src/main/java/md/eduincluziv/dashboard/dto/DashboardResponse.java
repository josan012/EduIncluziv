package md.eduincluziv.dashboard.dto;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.time.Instant;
import md.eduincluziv.user.domain.Role;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "dashboardType")
@JsonSubTypes({
        @JsonSubTypes.Type(value = ProfessionalDashboardResponse.class, name = "professional"),
        @JsonSubTypes.Type(value = AdministratorDashboardResponse.class, name = "administrator")
})
public sealed interface DashboardResponse permits ProfessionalDashboardResponse, AdministratorDashboardResponse {
    Role role();
    String heading();
    Instant generatedAt();
}
