package gg.drak.opentd.party;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

/**
 * A group of players who start games together. The leader is always one of the members; when
 * the leader starts a game, every other member who is free comes along.
 *
 * <p>Parties live only in memory: they end when the server stops.
 */
@Getter
public final class Party {
    @Setter(AccessLevel.PACKAGE)
    private UUID leader;
    /** Every member, the leader included, in the order they joined. */
    private final Set<UUID> members = new LinkedHashSet<>();
    /** Invited players, to when their invite runs out in epoch ms. */
    private final Map<UUID, Long> invites = new LinkedHashMap<>();

    Party(UUID leader) {
        this.leader = leader;
        members.add(leader);
    }

    public boolean isLeader(UUID uuid) {
        return leader.equals(uuid);
    }

    public int size() {
        return members.size();
    }

    /** Whether {@code uuid} holds an invite that has not run out at {@code now}. */
    boolean invited(UUID uuid, long now) {
        Long until = invites.get(uuid);
        return until != null && until > now;
    }

    void dropExpiredInvites(long now) {
        invites.values().removeIf(until -> until <= now);
    }
}
