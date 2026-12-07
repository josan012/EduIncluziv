package md.eduincluziv.security;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.entity.UserAccount;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public record AuthenticatedUser(UUID id, String email, String displayName, String passwordHash, Role role)
        implements UserDetails, ActorIdentity {

    public static AuthenticatedUser from(UserAccount account) {
        return new AuthenticatedUser(account.getId(), account.getEmail(), account.getDisplayName(),
                account.getPasswordHash(), account.getRole());
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public String getUsername() { return email; }

    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return true; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return true; }
}
