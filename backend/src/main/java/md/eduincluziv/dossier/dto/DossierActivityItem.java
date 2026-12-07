package md.eduincluziv.dossier.dto;

import java.time.LocalDate;
import java.util.UUID;

public record DossierActivityItem(LocalDate date, String resourceType, UUID resourceId) { }
