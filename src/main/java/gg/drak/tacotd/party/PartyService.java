package gg.drak.tacotd.party;

import gg.drak.tacotd.TacoTD;
import gg.drak.tacotd.config.Messages;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Parties: players invite each other into a group, and the leader's {@code /td play} brings
 * the whole group into the game. A party holds at most {@code parties.max-size} members, and
 * an invite lasts {@code parties.invite-seconds}.
 *
 * <p>A player is in at most one party. Leaving the server leaves the party; a party whose
 * leader leaves passes to its longest-standing member, and a party left with one member ends.
 */
public final class PartyService {
    private final TacoTD plugin;
    private final Map<UUID, Party> byMember = new ConcurrentHashMap<>();

    public PartyService(TacoTD plugin) {
        this.plugin = plugin;
    }

    private Messages messages() {
        return plugin.getMessages();
    }

    private int maxSize() {
        return plugin.getMainConfig().partyMaxSize();
    }

    // ---- lookup -------------------------------------------------------------------------

    public Party partyOf(Player player) {
        return player == null ? null : byMember.get(player.getUniqueId());
    }

    /** Every party, once each. */
    public Set<Party> all() {
        return new LinkedHashSet<>(byMember.values());
    }

    /** The online members of {@code party}, leader first. */
    public List<Player> online(Party party) {
        List<Player> out = new ArrayList<>();
        Player leader = Bukkit.getPlayer(party.getLeader());
        if (leader != null) {
            out.add(leader);
        }
        for (UUID uuid : party.getMembers()) {
            Player member = Bukkit.getPlayer(uuid);
            if (member != null && !party.isLeader(uuid)) {
                out.add(member);
            }
        }
        return out;
    }

    /** The online members of {@code player}'s party other than {@code player}; empty without a party. */
    public List<Player> others(Player player) {
        Party party = partyOf(player);
        List<Player> out = new ArrayList<>();
        if (party != null) {
            for (Player member : online(party)) {
                if (!member.equals(player)) {
                    out.add(member);
                }
            }
        }
        return out;
    }

    /** The names of the online players who have an open invite to {@code player}. */
    public List<String> inviters(Player player) {
        long now = System.currentTimeMillis();
        List<String> names = new ArrayList<>();
        for (Party party : all()) {
            Player leader = Bukkit.getPlayer(party.getLeader());
            if (leader != null && party.invited(player.getUniqueId(), now)) {
                names.add(leader.getName());
            }
        }
        return names;
    }

    // ---- making and joining -------------------------------------------------------------

    public void create(Player player) {
        if (partyOf(player) != null) {
            messages().send(player, "party.already-in");
            return;
        }
        Party party = new Party(player.getUniqueId());
        byMember.put(player.getUniqueId(), party);
        messages().send(player, "party.created", "max", maxSize());
    }

    /** Invites {@code target} into {@code player}'s party, making the party first if needed. */
    public void invite(Player player, Player target) {
        if (player.equals(target)) {
            messages().send(player, "party.invite-self");
            return;
        }
        Party party = partyOf(player);
        if (party == null) {
            party = new Party(player.getUniqueId());
            byMember.put(player.getUniqueId(), party);
        } else if (!party.isLeader(player.getUniqueId())) {
            messages().send(player, "party.not-leader");
            return;
        }
        if (party.getMembers().contains(target.getUniqueId())) {
            messages().send(player, "party.already-member", "player", target.getName());
            return;
        }
        if (partyOf(target) != null) {
            messages().send(player, "party.target-in-party", "player", target.getName());
            return;
        }
        long now = System.currentTimeMillis();
        party.dropExpiredInvites(now);
        if (party.size() >= maxSize()) {
            messages().send(player, "party.full", "max", maxSize());
            return;
        }
        int seconds = plugin.getMainConfig().partyInviteSeconds();
        party.getInvites().put(target.getUniqueId(), now + seconds * 1000L);
        messages().send(player, "party.invite-sent", "player", target.getName(), "seconds", seconds);
        messages().send(target, "party.invite-received", "player", player.getName(), "seconds", seconds);
    }

    /**
     * Accepts the invite of {@code leaderName}'s party, or with a blank name the only open
     * invite {@code player} holds.
     */
    public void accept(Player player, String leaderName) {
        if (partyOf(player) != null) {
            messages().send(player, "party.already-in");
            return;
        }
        Party party = invitingParty(player, leaderName);
        if (party == null) {
            return;
        }
        party.getInvites().remove(player.getUniqueId());
        if (party.size() >= maxSize()) {
            messages().send(player, "party.full", "max", maxSize());
            return;
        }
        broadcast(party, "party.joined", "player", player.getName());
        party.getMembers().add(player.getUniqueId());
        byMember.put(player.getUniqueId(), party);
        messages().send(player, "party.you-joined", "player", leaderName(party), "size", party.size(), "max", maxSize());
    }

    public void deny(Player player, String leaderName) {
        Party party = invitingParty(player, leaderName);
        if (party == null) {
            return;
        }
        party.getInvites().remove(player.getUniqueId());
        messages().send(player, "party.denied", "player", leaderName(party));
        Player leader = Bukkit.getPlayer(party.getLeader());
        messages().send(leader, "party.invite-denied", "player", player.getName());
    }

    /** The party whose open invite {@code player} means, or null after saying why there is none. */
    private Party invitingParty(Player player, String leaderName) {
        long now = System.currentTimeMillis();
        if (leaderName != null && !leaderName.isBlank()) {
            Player leader = Bukkit.getPlayerExact(leaderName);
            Party party = leader == null ? null : partyOf(leader);
            if (party == null || !party.invited(player.getUniqueId(), now)) {
                messages().send(player, "party.no-invite-from", "player", leaderName);
                return null;
            }
            return party;
        }
        List<Party> open = new ArrayList<>();
        for (Party party : all()) {
            if (party.invited(player.getUniqueId(), now)) {
                open.add(party);
            }
        }
        if (open.isEmpty()) {
            messages().send(player, "party.no-invites");
            return null;
        }
        if (open.size() > 1) {
            messages().send(player, "party.many-invites", "players", String.join(", ", inviters(player)));
            return null;
        }
        return open.get(0);
    }

    // ---- leaving ------------------------------------------------------------------------

    public void leave(Player player) {
        Party party = partyOf(player);
        if (party == null) {
            messages().send(player, "party.not-in");
            return;
        }
        remove(party, player.getUniqueId(), player.getName());
        messages().send(player, "party.left");
    }

    public void kick(Player player, String targetName) {
        Party party = partyOf(player);
        if (party == null) {
            messages().send(player, "party.not-in");
            return;
        }
        if (!party.isLeader(player.getUniqueId())) {
            messages().send(player, "party.not-leader");
            return;
        }
        UUID target = member(party, targetName);
        if (target == null || target.equals(player.getUniqueId())) {
            messages().send(player, "party.not-member", "player", targetName);
            return;
        }
        remove(party, target, targetName);
        messages().send(Bukkit.getPlayer(target), "party.kicked");
    }

    public void promote(Player player, String targetName) {
        Party party = partyOf(player);
        if (party == null) {
            messages().send(player, "party.not-in");
            return;
        }
        if (!party.isLeader(player.getUniqueId())) {
            messages().send(player, "party.not-leader");
            return;
        }
        UUID target = member(party, targetName);
        if (target == null || target.equals(player.getUniqueId())) {
            messages().send(player, "party.not-member", "player", targetName);
            return;
        }
        party.setLeader(target);
        party.getInvites().clear();
        broadcast(party, "party.new-leader", "player", name(target));
    }

    public void disband(Player player) {
        Party party = partyOf(player);
        if (party == null) {
            messages().send(player, "party.not-in");
            return;
        }
        if (!party.isLeader(player.getUniqueId())) {
            messages().send(player, "party.not-leader");
            return;
        }
        broadcast(party, "party.disbanded");
        end(party);
    }

    /** A player leaving the server leaves their party. */
    public void quit(Player player) {
        Party party = partyOf(player);
        if (party != null) {
            remove(party, player.getUniqueId(), player.getName());
        }
    }

    private void remove(Party party, UUID uuid, String name) {
        party.getMembers().remove(uuid);
        byMember.remove(uuid);
        if (party.getMembers().size() <= 1) {
            broadcast(party, "party.disbanded");
            end(party);
            return;
        }
        broadcast(party, "party.member-left", "player", name);
        if (party.isLeader(uuid)) {
            UUID next = party.getMembers().iterator().next();
            party.setLeader(next);
            party.getInvites().clear();
            broadcast(party, "party.new-leader", "player", name(next));
        }
    }

    private void end(Party party) {
        for (UUID uuid : party.getMembers()) {
            byMember.remove(uuid);
        }
        party.getMembers().clear();
        party.getInvites().clear();
    }

    // ---- talking ------------------------------------------------------------------------

    public void chat(Player player, String text) {
        Party party = partyOf(player);
        if (party == null) {
            messages().send(player, "party.not-in");
            return;
        }
        broadcast(party, "party.chat", "player", player.getName(), "message", text);
    }

    public void info(Player player) {
        Party party = partyOf(player);
        if (party == null) {
            messages().send(player, "party.not-in");
            List<String> inviters = inviters(player);
            if (!inviters.isEmpty()) {
                messages().send(player, "party.pending", "players", String.join(", ", inviters));
            }
            return;
        }
        List<String> names = new ArrayList<>();
        for (UUID uuid : party.getMembers()) {
            if (!party.isLeader(uuid)) {
                names.add(name(uuid));
            }
        }
        messages().send(player, "party.info", "leader", leaderName(party), "size", party.size(), "max", maxSize(),
                "members", names.isEmpty() ? "none" : String.join(", ", names));
    }

    // ---- helpers ------------------------------------------------------------------------

    /** The member of {@code party} named {@code name}, ignoring case, or null. */
    private static UUID member(Party party, String name) {
        for (UUID uuid : party.getMembers()) {
            if (name(uuid).equalsIgnoreCase(name)) {
                return uuid;
            }
        }
        return null;
    }

    /** The names of {@code player}'s fellow members, for tab completion. */
    public List<String> memberNames(Player player) {
        Party party = partyOf(player);
        List<String> names = new ArrayList<>();
        if (party != null) {
            for (UUID uuid : party.getMembers()) {
                if (!uuid.equals(player.getUniqueId())) {
                    names.add(name(uuid));
                }
            }
        }
        return names;
    }

    private static String leaderName(Party party) {
        return name(party.getLeader());
    }

    private static String name(UUID uuid) {
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name == null ? uuid.toString() : name;
    }

    private void broadcast(Party party, String key, Object... placeholders) {
        for (Player member : online(party)) {
            messages().send(member, key, placeholders);
        }
    }
}
