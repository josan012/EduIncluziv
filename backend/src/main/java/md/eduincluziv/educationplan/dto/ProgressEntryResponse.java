package md.eduincluziv.educationplan.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ProgressEntryResponse(UUID id, UUID educationPlanId, UUID objectiveId, UUID authorUserId,
                                    LocalDate observedOn, String observation, String evidenceDescription,
                                    Instant recordedAt) { }
