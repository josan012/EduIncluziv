package md.eduincluziv.auth.dto;

import java.util.List;

public record MfaConfirmationResponse(boolean enabled, List<String> recoveryCodes) {
}
