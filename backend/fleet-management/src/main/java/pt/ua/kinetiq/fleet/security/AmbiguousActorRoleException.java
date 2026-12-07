package pt.ua.kinetiq.fleet.security;

import pt.ua.kinetiq.fleet.lifecycle.domain.ActorRole;

import java.util.List;

/** O token não traz exatamente um papel do KinetiQ, por isso não se sabe em nome de quem agir (403). */
public class AmbiguousActorRoleException extends RuntimeException {

    private final List<ActorRole> roles;

    public AmbiguousActorRoleException(List<ActorRole> roles) {
        super("The token must carry exactly one KinetiQ role, found " + roles);
        this.roles = List.copyOf(roles);
    }

    public List<ActorRole> getRoles() {
        return roles;
    }
}
