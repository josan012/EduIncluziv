package md.eduincluziv.user.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.user.domain.AccountStatus;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.entity.UserAccount;
import md.eduincluziv.user.repository.UserAccountRepository;
import md.eduincluziv.user.service.UserAccessService;
import org.junit.jupiter.api.Test;

class UserAccessQueryContractTest {

    private final UserAccountRepository users = org.mockito.Mockito.mock(UserAccountRepository.class);
    private final UserAccessQuery access = new UserAccessService(users);

    @Test
    void returnsTheCurrentActiveRoleWhenItIsAllowed() {
        UUID userId = UUID.randomUUID();
        UserAccount account = activeAccount(Role.PSYCHOLOGIST);
        when(users.findById(userId)).thenReturn(Optional.of(account));

        assertEquals(Role.PSYCHOLOGIST,
                access.requireActiveRole(userId, Set.of(Role.PSYCHOLOGIST, Role.SUPPORT_TEACHER)));
    }

    @Test
    void rejectsInactiveAndDisallowedAccounts() {
        UUID suspendedId = UUID.randomUUID();
        UUID disallowedId = UUID.randomUUID();
        UserAccount suspendedAccount = account(Role.ADMIN, AccountStatus.SUSPENDED);
        UserAccount disallowedAccount = activeAccount(Role.NO_ROLE);
        when(users.findById(suspendedId)).thenReturn(Optional.of(suspendedAccount));
        when(users.findById(disallowedId)).thenReturn(Optional.of(disallowedAccount));

        assertThrows(ApiException.class, () -> access.requireActiveRole(suspendedId, Set.of(Role.ADMIN)));
        assertThrows(ApiException.class, () -> access.requireActiveRole(disallowedId, Set.of(Role.ADMIN)));
    }

    @Test
    void rejectsMissingAccountsAndRequiresAnActiveAdministrator() {
        UUID missingId = UUID.randomUUID();
        UUID administratorId = UUID.randomUUID();
        UserAccount administrator = activeAccount(Role.ADMIN);
        when(users.findById(missingId)).thenReturn(Optional.empty());
        when(users.findById(administratorId)).thenReturn(Optional.of(administrator));

        assertThrows(ApiException.class, () -> access.requireActiveRole(missingId, Set.of(Role.ADMIN)));
        access.requireActiveAdministrator(administratorId);
    }

    private static UserAccount activeAccount(Role role) {
        return account(role, AccountStatus.ACTIVE);
    }

    private static UserAccount account(Role role, AccountStatus status) {
        UserAccount account = mock(UserAccount.class);
        when(account.getRole()).thenReturn(role);
        when(account.getStatus()).thenReturn(status);
        return account;
    }
}
