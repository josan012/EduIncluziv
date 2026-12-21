package md.eduincluziv.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class UserDirectoryQueryContractTest {

    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final UserAccessQuery access = mock(UserAccessQuery.class);
    private final UserDirectoryService directory = new UserDirectoryService(users, access);

    @Test
    void activeAdministratorGetsOnlyExistingDisplayNamesFromOneBatch() {
        UUID administratorId = UUID.randomUUID();
        UUID existingId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();
        var existing = mock(UserAccountRepository.UserDisplayNameProjection.class);
        when(existing.getId()).thenReturn(existingId);
        when(existing.getDisplayName()).thenReturn("Mihai Specialist");
        when(users.findDisplayNamesByIdIn(Set.of(existingId, missingId))).thenReturn(java.util.List.of(existing));

        Map<UUID, String> result = directory.displayNamesByIds(administratorId, Set.of(existingId, missingId));

        assertThat(result).containsExactly(Map.entry(existingId, "Mihai Specialist"));
        verify(access).requireActiveAdministrator(administratorId);
        verify(users).findDisplayNamesByIdIn(Set.of(existingId, missingId));
    }

    @Test
    void rejectedRequesterCannotUseDirectoryLookup() {
        UUID requesterId = UUID.randomUUID();
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Denied."))
                .when(access).requireActiveAdministrator(requesterId);

        assertThrows(ApiException.class,
                () -> directory.displayNamesByIds(requesterId, Set.of(UUID.randomUUID())));

        verifyNoInteractions(users);
    }

    @Test
    void emptyAndOversizedBatchesNeverIssueRepositoryQueries() {
        UUID administratorId = UUID.randomUUID();
        assertThat(directory.displayNamesByIds(administratorId, Set.of())).isEmpty();

        Set<UUID> oversizedBatch = new HashSet<>();
        while (oversizedBatch.size() <= 100) {
            oversizedBatch.add(UUID.randomUUID());
        }
        assertThrows(ApiException.class, () -> directory.displayNamesByIds(administratorId, oversizedBatch));

        verify(access, org.mockito.Mockito.times(2)).requireActiveAdministrator(administratorId);
        verifyNoInteractions(users);
    }
}
