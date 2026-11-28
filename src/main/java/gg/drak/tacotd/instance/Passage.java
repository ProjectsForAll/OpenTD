package gg.drak.tacotd.instance;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;

/**
 * Teleports TacoTD itself makes into or out of an instance. Players in a run or an edit
 * session cannot teleport out of their instance any other way ({@link InstanceListener}): a run
 * is only left through TacoTD, which sends the player back where they came from, and
 * nothing made in creative leaves an edit instance. TacoTD's own moves are let through.
 */
public final class Passage {
    private final Set<UUID> allowed = ConcurrentHashMap.newKeySet();

    public void allow(Player player) {
        allowed.add(player.getUniqueId());
    }

    public void done(Player player) {
        allowed.remove(player.getUniqueId());
    }

    public boolean isAllowed(Player player) {
        return allowed.contains(player.getUniqueId());
    }
}
