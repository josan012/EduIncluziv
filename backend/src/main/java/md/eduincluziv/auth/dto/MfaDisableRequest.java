package md.eduincluziv.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MfaDisableRequest(
        @NotBlank @Size(max = 72) String currentPassword,
        @NotBlank @Size(max = 64) String code) {
}
