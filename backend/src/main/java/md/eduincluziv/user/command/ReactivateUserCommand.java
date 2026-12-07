package md.eduincluziv.user.command;

import java.util.UUID;
import md.eduincluziv.common.security.ActorIdentity;
import md.eduincluziv.user.dto.UserResponse;
import md.eduincluziv.user.service.UserAdministrationService;

public record ReactivateUserCommand(UUID targetId,
                                    UserAdministrationService receiver) implements Command<UserResponse> {
    @Override public UserResponse execute(ActorIdentity actor) { return receiver.reactivate(actor.id(), targetId); }
}
