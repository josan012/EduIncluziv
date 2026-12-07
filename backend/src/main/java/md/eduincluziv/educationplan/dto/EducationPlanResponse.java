package md.eduincluziv.educationplan.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import md.eduincluziv.educationplan.domain.EducationPlanStatus;
import md.eduincluziv.educationplan.domain.EducationPlanType;

public record EducationPlanResponse(UUID id, UUID studentId, UUID responsibleSpecialistId,
                                    EducationPlanType planType, String title, String description,
                                    String academicYear, LocalDate startDate, LocalDate endDate,
                                    EducationPlanStatus status, Instant createdAt, Instant updatedAt,
                                    long version) { }
