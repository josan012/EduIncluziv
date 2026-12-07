package md.eduincluziv.user.dto;

import jakarta.validation.constraints.NotNull;
import md.eduincluziv.user.domain.Role;

public record ChangeRoleRequest(@NotNull Role role) {
}
