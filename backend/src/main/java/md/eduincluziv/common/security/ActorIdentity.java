package md.eduincluziv.common.security;

import java.util.UUID;

/** Minimal authenticated caller identity shared across feature boundaries. */
public interface ActorIdentity {
    UUID id();
}
