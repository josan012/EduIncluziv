package md.eduincluziv.educationplan.mapper;

import md.eduincluziv.educationplan.dto.ProgressEntryResponse;
import md.eduincluziv.educationplan.entity.ProgressEntry;
import org.springframework.stereotype.Component;

@Component
public class ProgressEntryMapper {
    public ProgressEntryResponse toResponse(ProgressEntry entry) {
        return new ProgressEntryResponse(entry.getId(), entry.getEducationPlanId(), entry.getObjectiveId(),
                entry.getAuthorUserId(), entry.getObservedOn(), entry.getObservation(),
                entry.getEvidenceDescription(), entry.getRecordedAt());
    }
}
