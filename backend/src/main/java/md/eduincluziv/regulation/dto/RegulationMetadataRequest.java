package md.eduincluziv.regulation.dto;
import java.time.LocalDate;import java.util.Set;import jakarta.validation.constraints.*;import md.eduincluziv.regulation.domain.RegulationCategory;import md.eduincluziv.user.domain.Role;
public record RegulationMetadataRequest(@NotBlank @Size(max=200) String title,@NotBlank @Size(max=2000) String description,@NotNull RegulationCategory category,LocalDate effectiveFrom,LocalDate effectiveTo,Set<Role> visibleRoles){}
