package md.eduincluziv.educationplan.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import md.eduincluziv.educationplan.domain.PlanTransitionAction;

public record PlanTransitionRequest(@NotNull PlanTransitionAction action,
                                    @NotNull @PositiveOrZero Long version) { }
