package md.eduincluziv.user.api;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Returns minimal directory labels to an active administrator in one bounded batch. */
public interface UserDirectoryQuery {

    /**
     * Resolves existing display names for at most 100 users. Missing accounts are omitted.
     * The requester is reauthorized from the current User account state on each call.
     */
    Map<UUID, String> displayNamesByIds(UUID administratorId, Set<UUID> userIds);
}
