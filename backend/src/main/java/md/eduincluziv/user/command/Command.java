package md.eduincluziv.user.command;

import md.eduincluziv.common.security.ActorIdentity;

public interface Command<R> {
    R execute(ActorIdentity actor);
}
