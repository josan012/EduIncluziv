package md.eduincluziv.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.user.api.AccountAuthenticationOperations;
import md.eduincluziv.user.api.AccountStatus;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserResponse;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class UserAccountAuthenticationProviderTest {

    @Test
    void returnsSecurityPrincipalWithoutPasswordMaterialAfterOwnerVerification() {
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        UserResponse user = new UserResponse(UUID.randomUUID(), "admin@example.org", "Admin", Role.ADMIN,
                AccountStatus.ACTIVE, Instant.EPOCH, false, Instant.EPOCH);
        when(accounts.authenticate("admin@example.org", "fictional-password")).thenReturn(Optional.of(user));
        UserAccountAuthenticationProvider provider = new UserAccountAuthenticationProvider(accounts);

        var authentication = provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                "admin@example.org", "fictional-password"));

        assertThat(authentication.getPrincipal()).isInstanceOf(AuthenticatedUser.class);
        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
        assertThat(principal.id()).isEqualTo(user.id());
        assertThat(principal.getPassword()).isEmpty();
        assertThat(authentication.getCredentials()).isNull();
        assertThat(authentication.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");
        verify(accounts).authenticate("admin@example.org", "fictional-password");
    }

    @Test
    void mapsOwnerRejectionToGenericBadCredentials() {
        AccountAuthenticationOperations accounts = mock(AccountAuthenticationOperations.class);
        when(accounts.authenticate("admin@example.org", "wrong-password")).thenReturn(Optional.empty());
        UserAccountAuthenticationProvider provider = new UserAccountAuthenticationProvider(accounts);

        assertThatThrownBy(() -> provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                "admin@example.org", "wrong-password"))).isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid credentials.");
    }
}
