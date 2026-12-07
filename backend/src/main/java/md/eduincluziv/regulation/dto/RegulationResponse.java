package md.eduincluziv.regulation.dto;
import java.time.Instant;import java.time.LocalDate;import java.util.Set;import java.util.UUID;import md.eduincluziv.regulation.domain.*;import md.eduincluziv.user.domain.Role;
public record RegulationResponse(UUID id,String title,String description,RegulationCategory category,String originalFilename,String mediaType,long fileSize,String sha256,RegulationStatus status,LocalDate effectiveFrom,LocalDate effectiveTo,Set<Role> visibleRoles,Instant createdAt,long version){}
