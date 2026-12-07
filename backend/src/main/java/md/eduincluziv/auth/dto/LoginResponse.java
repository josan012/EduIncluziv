package md.eduincluziv.auth.dto;

import md.eduincluziv.user.dto.UserResponse;

public record LoginResponse(boolean mfaRequired, UserResponse user) {
    public static LoginResponse mfaChallenge() { return new LoginResponse(true, null); }
    public static LoginResponse authenticated(UserResponse user) { return new LoginResponse(false, user); }
}
