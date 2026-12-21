package md.eduincluziv.user.dto;

import jakarta.validation.constraints.NotNull;
import md.eduincluziv.user.api.Role;

public record ChangeRoleRequest(@NotNull Role role) {
}
