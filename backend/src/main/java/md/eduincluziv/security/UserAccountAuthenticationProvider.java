package md.eduincluziv.security;

import md.eduincluziv.user.api.AccountAuthenticationOperations;
import md.eduincluziv.user.api.UserResponse;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

/** Spring Security adapter; credential verification stays inside the User account owner. */
public final class UserAccountAuthenticationProvider implements AuthenticationProvider {

    private final AccountAuthenticationOperations accounts;

    public UserAccountAuthenticationProvider(AccountAuthenticationOperations accounts) {
        this.accounts = accounts;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        if (!(authentication.getCredentials() instanceof String rawPassword)) {
            throw new BadCredentialsException("Invalid credentials.");
        }
        UserResponse account = accounts.authenticate(authentication.getName(), rawPassword)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        AuthenticatedUser principal = new AuthenticatedUser(
                account.id(), account.email(), account.displayName(), "", account.role());
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
