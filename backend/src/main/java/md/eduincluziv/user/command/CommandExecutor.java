package md.eduincluziv.user.command;

import java.util.Set;
import md.eduincluziv.common.exception.ApiException;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.domain.Role;
import md.eduincluziv.user.service.UserAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Central authorization gate for the small set of administrative commands. */
@Component
public final class CommandExecutor {
    private final UserAccessService access;
    public CommandExecutor(UserAccessService access) { this.access = access; }

    public <R> R execute(ActorIdentity actor, Command<R> command) {
        if (actor == null || command == null)
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not authorized to access this resource.");
        access.requireActiveRole(actor.id(), Set.of(Role.ADMIN));
        return command.execute(actor);
    }
}
