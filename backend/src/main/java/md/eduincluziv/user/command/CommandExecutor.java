package md.eduincluziv.user.command;

import java.util.Set;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.api.Role;
import md.eduincluziv.user.api.UserAccessQuery;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Central authorization gate for the small set of administrative commands. */
@Component
public final class CommandExecutor {
    private final UserAccessQuery access;
    public CommandExecutor(UserAccessQuery access) { this.access = access; }

    public <R> R execute(ActorIdentity actor, Command<R> command) {
        if (actor == null || command == null)
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not authorized to access this resource.");
        access.requireActiveRole(actor.id(), Set.of(Role.ADMIN));
        return command.execute(actor);
    }
}
