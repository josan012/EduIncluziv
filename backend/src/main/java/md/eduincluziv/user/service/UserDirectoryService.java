package md.eduincluziv.user.service;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.user.api.UserAccessQuery;
import md.eduincluziv.user.api.UserDirectoryQuery;
import md.eduincluziv.user.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserDirectoryService implements UserDirectoryQuery {
    private static final int MAX_BATCH_SIZE = 100;

    private final UserAccountRepository users;
    private final UserAccessQuery access;

    public UserDirectoryService(UserAccountRepository users, UserAccessQuery access) {
        this.users = users;
        this.access = access;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> displayNamesByIds(UUID administratorId, Set<UUID> userIds) {
        access.requireActiveAdministrator(administratorId);
        if (userIds.size() > MAX_BATCH_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DIRECTORY_BATCH_TOO_LARGE",
                    "The directory lookup exceeds the maximum batch size.");
        }
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return users.findDisplayNamesByIdIn(userIds).stream()
                .collect(Collectors.toUnmodifiableMap(
                        UserAccountRepository.UserDisplayNameProjection::getId,
                        UserAccountRepository.UserDisplayNameProjection::getDisplayName));
    }
}
