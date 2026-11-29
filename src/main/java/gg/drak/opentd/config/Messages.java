package gg.drak.opentd.config;

import gg.drak.opentd.OpenTD;
import gg.drak.opentd.util.Text;
import gg.drak.thebase.storage.resources.flat.simple.SimpleConfiguration;
import java.util.LinkedHashMap;
import java.util.Map;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;

/**
 * {@code messages.yml}: every player-facing line, in MiniMessage. Placeholders are written
 * {@code {name}} and passed as alternating name/value pairs; {@code {prefix}} is always
 * available. A message set to an empty string is never sent.
 *
 * <p>The palette follows the other DrakGG plugins: a gradient name in dark gray brackets, gray
 * text, white values, green for success, red for errors and yellow for warnings.
 *
 * <p>The defaults live in a static map because {@link #init()} runs from the superclass
 * constructor, before instance fields exist.
 */
public final class Messages extends SimpleConfiguration {
    private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();

    static {
        d("prefix", "<dark_gray>[<gradient:#ffb347:#ff5e3a><bold>OpenTD</bold></gradient><dark_gray>]</dark_gray> ");

        d("general.players-only", "{prefix}<red>Only players can use this.");
        d("general.no-permission", "{prefix}<red>You do not have permission to do that.");
        d("general.unknown-player", "{prefix}<red>No online player named <white>{player}</white>.");
        d("general.error", "{prefix}<red>Something went wrong. Check the console.");
        d("general.usage", "{prefix}<red>Usage: <white>{usage}</white>");
        d("general.reloaded", "{prefix}<green>Configuration, enemies, waves, towers and maps reloaded.");
        d("general.busy", "{prefix}<red>You cannot do that while playing or editing a map.");
        d("general.worldedit-missing", "{prefix}<red>WorldEdit is not installed, so maps cannot be loaded.");
        d("general.world-missing", "{prefix}<red>The OpenTD world is not loaded. Check the console.");
        d("general.bad-number", "{prefix}<red><white>{value}</white> is not a valid number.");

        d("help.player", "{prefix}<gray>Commands:"
                + "<newline><white>/td list</white> <dark_gray>-</dark_gray> <gray>maps you can play"
                + "<newline><white>/td play <map> (normal|infinite)</white> <dark_gray>-</dark_gray> <gray>start a game; infinite never ends"
                + "<newline><white>/td join <player></white> <dark_gray>-</dark_gray> <gray>join someone's game"
                + "<newline><white>/td party help</white> <dark_gray>-</dark_gray> <gray>play with friends in a party"
                + "<newline><white>/td start</white> <dark_gray>-</dark_gray> <gray>send the next wave"
                + "<newline><white>/td leave</white> <dark_gray>-</dark_gray> <gray>leave your game"
                + "<newline><white>/td spawn</white> <dark_gray>-</dark_gray> <gray>go to the main spawn");
        d("help.party", "{prefix}<gray>Party commands:"
                + "<newline><white>/td party</white> <dark_gray>-</dark_gray> <gray>who is in your party"
                + "<newline><white>/td party invite <player></white> <dark_gray>-</dark_gray> <gray>invite someone (makes a party)"
                + "<newline><white>/td party accept|deny (<player>)</white> <dark_gray>-</dark_gray> <gray>answer an invite"
                + "<newline><white>/td party leave</white> <dark_gray>-</dark_gray> <gray>leave your party"
                + "<newline><white>/td party kick|promote <player></white> <dark_gray>-</dark_gray> <gray>leader only"
                + "<newline><white>/td party disband</white> <dark_gray>-</dark_gray> <gray>leader only"
                + "<newline><white>/td party chat <message></white> <dark_gray>-</dark_gray> <gray>talk to your party"
                + "<newline><gray>The leader's <white>/td play <map></white> brings the whole party.");
        d("help.admin-hint", "<gray>Admin commands: <white>/td admin help</white>");
        d("help.admin", "{prefix}<gray>Admin commands:"
                + "<newline><white>/td admin create <map></white> <dark_gray>-</dark_gray> <gray>make a map and edit it"
                + "<newline><white>/td admin edit <map></white> <dark_gray>-</dark_gray> <gray>edit a map"
                + "<newline><white>/td admin save|exit|discard</white> <dark_gray>-</dark_gray> <gray>while editing"
                + "<newline><white>/td admin name|description <text></white> <dark_gray>-</dark_gray> <gray>while editing"
                + "<newline><white>/td admin path (<id>|delete <id>)</white> <dark_gray>-</dark_gray> <gray>choose or make a path"
                + "<newline><white>/td admin placement</white> <dark_gray>-</dark_gray> <gray>get a Place Placement Block"
                + "<newline><white>/td admin enable|disable|delete|info <map></white>"
                + "<newline><white>/td admin set <map> <setting> <value></white> <dark_gray>-</dark_gray> <gray>name, description, time, lives, money, waves, max-players"
                + "<newline><white>/td admin list|towers|enemies|waves|games</white>"
                + "<newline><white>/td admin end <player></white> <dark_gray>-</dark_gray> <gray>stop a player's game"
                + "<newline><white>/td admin set-main-spawn</white>, <white>/td admin reload</white>"
                + "<newline><white>/tdpos1</white>, <white>/tdpos2</white> <dark_gray>-</dark_gray> <gray>bounds corners where you stand");

        d("main-spawn.teleported", "{prefix}<gray>Sent you to the main spawn.");
        d("main-spawn.set", "{prefix}<green>Set the main spawn to where you stand.");
        d("main-spawn.not-here", "{prefix}<red>The main spawn cannot be in the OpenTD world.");

        // ---- maps -----------------------------------------------------------------------
        d("map.unknown", "{prefix}<red>No map named <white>{map}</white>.");
        d("map.unavailable", "{prefix}<red><white>{map}</white> is not open to play right now.");
        d("map.no-waves", "{prefix}<red><white>{map}</white> uses wave set <white>{waves}</white>, which has no waves.");
        d("map.no-room", "{prefix}<red>Every instance is in use. Try again in a moment.");
        d("map.list", "{prefix}<gray>Maps: {maps}");
        d("map.list-empty", "{prefix}<gray>There are no maps to play yet.");
        d("map.list-entry", "<click:run_command:'/td play {id}'><hover:show_text:'{description}<newline><gray>Up to {max} players<newline><yellow>Click to play'>{name}</hover></click>");

        // ---- games ----------------------------------------------------------------------
        d("game.loading", "{prefix}<gray>Loading {map} <dark_gray>({type})</dark_gray><gray>...");
        d("game.unknown-type", "{prefix}<red>No game type named <white>{type}</white>. <gray>Types: <white>{types}");
        d("game.infinite", "{prefix}<light_purple>Infinite mode: <gray>the waves never stop. After wave <white>{waves}</white><gray>, "
                + "enemies gain <white>{step}%</white> <gray>health every wave.");
        d("game.load-failed", "{prefix}<red><white>{map}</white> could not be loaded. Check the console.");
        d("game.title", "{map}");
        d("game.subtitle", "{description}");
        d("game.entered", "{prefix}<gray>Welcome to {map}<gray>. You have <green>${money}</green> <gray>and <red>{lives} lives</red><gray>. "
                + "Right click a glowing pad to build a tower, then use <green>Start Wave</green><gray>.");
        d("game.not-playing", "{prefix}<red>You are not in a game.");
        d("game.left", "{prefix}<gray>You left {map}<gray>.");
        d("game.player-left", "{prefix}<white>{player}</white> <gray>left the game.");
        d("game.joined", "{prefix}<white>{player}</white> <gray>joined the game.");
        d("game.host-not-playing", "{prefix}<red><white>{player}</white> is not in a game.");
        d("game.full", "{prefix}<red>That game is full ({max} players).");
        d("game.stopped", "{prefix}<yellow>An admin ended this game.");
        d("game.wave-running", "<yellow>A wave is already coming.");
        d("game.wave-title", "<gold><bold>Wave {wave}");
        d("game.wave-subtitle", "<gray>{enemies} enemies <dark_gray>|</dark_gray> <gray>wave {wave} of {waves}");
        d("game.wave-cleared", "{prefix}<green>Wave {wave} cleared! <gray>+<green>${bonus}</green> <gray>(you have <green>${money}</green><gray>).");
        d("game.auto-on", "{prefix}<white>{player}</white> <gray>turned auto-start <gold>on</gold><gray>.");
        d("game.auto-off", "{prefix}<white>{player}</white> <gray>turned auto-start <gray>off.");
        d("game.leaked", "<red>{enemy} <red>got through! <white>-{lost}</white> <red>❤ <gray>({lives} left)");
        d("game.too-poor", "{prefix}<red>That costs <white>${cost}</white>; you have <white>${money}</white>.");
        d("game.built", "<white>{player}</white> <gray>built {tower} <dark_gray>|</dark_gray> <green>${money}</green>");
        d("game.upgraded", "<white>{player}</white> <gray>upgraded to {tower} <dark_gray>|</dark_gray> <green>${money}</green>");
        d("game.sold", "<white>{player}</white> <gray>sold {tower} <gray>for <green>${refund}</green> <dark_gray>|</dark_gray> <green>${money}</green>");
        d("game.upgrade-missing", "{prefix}<red>The upgrade <white>{tower}</white> does not exist.");
        d("game.status", "<gold>Wave {wave}/{waves} <dark_gray>|</dark_gray> <red>❤ {lives} <dark_gray>|</dark_gray> <green>${money} "
                + "<dark_gray>|</dark_gray> <gray>Building");
        d("game.status-wave", "<gold>Wave {wave}/{waves} <dark_gray>|</dark_gray> <red>❤ {lives} <dark_gray>|</dark_gray> <green>${money} "
                + "<dark_gray>|</dark_gray> <yellow>{enemies} enemies");
        d("game.won-title", "<green><bold>Victory!");
        d("game.won-subtitle", "<gray>Every wave held with <red>{lives} ❤</red> <gray>left");
        d("game.lost-title", "<red><bold>Defeat");
        d("game.lost-subtitle", "<gray>You made it to wave <white>{wave}");
        d("game.won", "{prefix}<green>You defended {map}<green>!");
        d("game.lost", "{prefix}<red>{map} <red>fell on wave <white>{wave}</white>.");

        // ---- parties --------------------------------------------------------------------
        d("party.created", "{prefix}<green>Made a party. <gray>It holds <white>{max}</white> players; add them with <white>/td party invite <player></white>.");
        d("party.already-in", "{prefix}<red>You are already in a party. <gray>Leave it with <white>/td party leave</white>.");
        d("party.not-in", "{prefix}<red>You are not in a party.");
        d("party.not-leader", "{prefix}<red>Only the party leader can do that.");
        d("party.invite-self", "{prefix}<red>You cannot invite yourself.");
        d("party.already-member", "{prefix}<red><white>{player}</white> is already in your party.");
        d("party.target-in-party", "{prefix}<red><white>{player}</white> is already in a party.");
        d("party.full", "{prefix}<red>That party is full ({max} players).");
        d("party.invite-sent", "{prefix}<green>Invited <white>{player}</white> <gray>(open for {seconds} seconds).");
        d("party.invite-received", "{prefix}<white>{player}</white> <gray>invited you to their party. "
                + "<click:run_command:'/td party accept {player}'><hover:show_text:'<green>Join the party'><green>[Accept]</green></hover></click> "
                + "<click:run_command:'/td party deny {player}'><hover:show_text:'<red>Turn it down'><red>[Deny]</red></hover></click>");
        d("party.no-invites", "{prefix}<red>You have no open party invites.");
        d("party.no-invite-from", "{prefix}<red>You have no open invite from <white>{player}</white>.");
        d("party.many-invites", "{prefix}<yellow>You have several invites; name one: <white>{players}</white>");
        d("party.pending", "{prefix}<gray>Open invites from: <white>{players}</white>");
        d("party.you-joined", "{prefix}<green>You joined <white>{player}</white>'s party <gray>({size}/{max}).");
        d("party.joined", "{prefix}<white>{player}</white> <gray>joined the party.");
        d("party.denied", "{prefix}<gray>Turned down <white>{player}</white>'s invite.");
        d("party.invite-denied", "{prefix}<white>{player}</white> <gray>turned down your invite.");
        d("party.left", "{prefix}<gray>You left your party.");
        d("party.member-left", "{prefix}<white>{player}</white> <gray>left the party.");
        d("party.kicked", "{prefix}<yellow>You were removed from your party.");
        d("party.not-member", "{prefix}<red><white>{player}</white> is not in your party.");
        d("party.new-leader", "{prefix}<white>{player}</white> <gray>now leads the party.");
        d("party.disbanded", "{prefix}<yellow>Your party ended.");
        d("party.chat", "<dark_gray>[<light_purple>Party</light_purple>]</dark_gray> <white>{player}</white><dark_gray>:</dark_gray> <gray>{message}");
        d("party.info", "{prefix}<gray>Party <dark_gray>(</dark_gray><white>{size}/{max}</white><dark_gray>)</dark_gray>: "
                + "<gray>leader <white>{leader}</white><gray>, members <white>{members}");
        d("party.only-leader-plays", "{prefix}<red>Only your party leader can start a game. <gray>Use <white>/td party leave</white> to play alone.");
        d("party.member-busy", "{prefix}<yellow><white>{player}</white> is playing or editing and stays behind.");
        d("party.too-big", "{prefix}<red>{map} <red>takes up to <white>{max}</white> players; your party has <white>{size}</white>.");

        // ---- admin ----------------------------------------------------------------------
        d("admin.bad-id", "{prefix}<red><white>{map}</white> is not a valid id: use 1-32 of a-z, 0-9, _ and -.");
        d("admin.exists", "{prefix}<red>A map named <white>{map}</white> already exists.");
        d("admin.created", "{prefix}<green>Created map <white>{map}</white>.");
        d("admin.deleted", "{prefix}<green>Deleted map <white>{map}</white> <gray>(moved to maps/.deleted).");
        d("admin.in-edit", "{prefix}<red><white>{map}</white> is being edited right now.");
        d("admin.enabled", "{prefix}<green>Enabled <white>{map}</white>.");
        d("admin.disabled", "{prefix}<yellow>Disabled <white>{map}</white>.");
        d("admin.not-ready", "{prefix}<yellow><white>{map}</white> cannot be played until it has: <white>{missing}</white>.");
        d("admin.set", "{prefix}<green>Set <white>{setting}</white> of <white>{map}</white> to <white>{value}</white>.");
        d("admin.unknown-waves", "{prefix}<red>No wave set <white>{waves}</white>. Sets: <white>{sets}</white>");
        d("admin.list", "{prefix}<gray>Maps: {maps}");
        d("admin.towers", "{prefix}<gray>Towers: <white>{towers}");
        d("admin.enemies", "{prefix}<gray>Enemies: <white>{enemies}");
        d("admin.waves", "{prefix}<gray>Wave sets: <white>{waves}");
        d("admin.games", "{prefix}<gray>{count} instances: <white>{games}");
        d("admin.ended", "{prefix}<green>Ended the game of <white>{player}</white>.");
        d("admin.info", "{prefix}<gray>Map <white>{map}</white>: {name} <dark_gray>(</dark_gray>{state}<dark_gray>)"
                + "<newline><gray>Description: {description}"
                + "<newline><gray>Size: <white>{size}</white>"
                + "<newline><gray>Paths: <white>{paths}</white> <gray>(<white>{entrances}</white> entrances, <white>{exits}</white> exits), "
                + "placements: <white>{placements}</white>"
                + "<newline><gray>Time: <white>{time}</white>, lives: <white>{lives}</white>, money: <white>{money}</white>, "
                + "waves: <white>{waves}</white>, max players: <white>{max}</white>"
                + "<newline><gray>Missing: <white>{missing}</white>");

        // ---- editing --------------------------------------------------------------------
        d("edit.already-editing", "{prefix}<red>You are already editing <white>{map}</white>.");
        d("edit.taken", "{prefix}<red><white>{player}</white> is already editing <white>{map}</white>.");
        d("edit.not-editing", "{prefix}<red>You are not editing a map.");
        d("edit.loading", "{prefix}<gray>Loading <white>{map}</white> for editing...");
        d("edit.entered", "{prefix}<green>Editing <white>{map}</white>. <gray>Use the nether star for the editor menu.");
        d("edit.entered-empty", "{prefix}<gray>This map is blank: build it, set its bounds with the wand, then add a spawn, paths and placement blocks.");
        d("edit.exited", "{prefix}<gray>Stopped editing <white>{map}</white>.");
        d("edit.discarded", "{prefix}<yellow>Stopped editing <white>{map}</white>; unsaved changes were discarded.");
        d("edit.saving", "{prefix}<gray>Saving <white>{map}</white>...");
        d("edit.saved", "{prefix}<green>Saved <white>{map}</white>: <white>{blocks}</white> blocks, <white>{paths}</white> paths, "
                + "<white>{placements}</white> placement blocks. <gray>It is <white>{state}</white>.");
        d("edit.saved-no-bounds", "{prefix}<red>Set the map bounds before saving <white>{map}</white>.");
        d("edit.outside-bounds", "{prefix}<yellow>{what} is outside the bounds and was not saved.");
        d("edit.outside", "<red>That is outside your edit area.");
        d("edit.corner-outside", "{prefix}<red>That corner is outside your edit area.");
        d("edit.wand-pos", "{prefix}<gray>Position <white>{corner}</white> set to <white>{x} {y} {z}</white>.");
        d("edit.selection", "{prefix}<gray>Selection: <white>{sx} x {sy} x {sz}</white> <gray>({blocks} blocks).");
        d("edit.no-selection", "{prefix}<red>Select both corners with the wand first.");
        d("edit.bounds-set", "{prefix}<green>Map bounds set: <white>{sx} x {sy} x {sz}</white>.");
        d("edit.spawn-set", "{prefix}<green>Player spawn set at <white>{x} {y} {z}</white>.");
        d("edit.name-set", "{prefix}<green>Name set to {name}<green>. <gray>Save to keep it.");
        d("edit.description-set", "{prefix}<green>Description set to {description}<green>. <gray>Save to keep it.");
        d("edit.name-hint", "{prefix}<gray>Type <click:suggest_command:'/td admin name '><white>/td admin name <text></white></click> <gray>(MiniMessage works).");
        d("edit.description-hint", "{prefix}<gray>Type <click:suggest_command:'/td admin description '><white>/td admin description <text></white></click> <gray>(MiniMessage works).");
        d("edit.path-hint", "{prefix}<gray>Type <click:suggest_command:'/td admin path '><white>/td admin path <id></white></click> <gray>to make a path.");
        d("edit.path-bad-id", "{prefix}<red><white>{path}</white> is not a valid path id: use 1-24 of a-z, 0-9, _ and -.");
        d("edit.path-created", "{prefix}<green>Made path <white>{path}</white>; the path, entrance and exit tools now work on it.");
        d("edit.path-selected", "{prefix}<gray>Now working on path <white>{path}</white>.");
        d("edit.path-deleted", "{prefix}<yellow>Deleted path <white>{path}</white>.");
        d("edit.path-unknown", "{prefix}<red>No path named <white>{path}</white>.");
        d("edit.path-list", "{prefix}<gray>Current path: <white>{path}</white>. Paths: <white>{paths}</white>");
        d("edit.points-cleared", "{prefix}<yellow>Removed every point of path <white>{path}</white>.");
        d("edit.point-added", "<yellow>{path}</yellow> <gray>point <white>#{number}</white> at <white>{x} {y} {z}</white>");
        d("edit.point-removed", "<yellow>{path}</yellow> <gray>now has <white>{number}</white> points");
        d("edit.point-none", "<red>Path {path} has no points.");
        d("edit.entrance-added", "{prefix}<green>Entrance added to path <white>{path}</white> at <white>{x} {y} {z}</white>.");
        d("edit.exit-added", "{prefix}<green>Exit added to path <white>{path}</white> at <white>{x} {y} {z}</white>.");
        d("edit.entrance-removed", "{prefix}<yellow>Removed an entrance of path <white>{path}</white>.");
        d("edit.exit-removed", "{prefix}<yellow>Removed an exit of path <white>{path}</white>.");
        d("edit.end-none-near", "<red>Nothing of that kind near where you aimed.");
        d("edit.placement-added", "<aqua>Placement block added <gray>({count} total)");
        d("edit.placement-removed", "<yellow>Placement block removed <gray>({count} total)");
        d("edit.placement-exists", "<red>There is already a placement block there.");
        d("edit.placement-none-near", "<red>No placement block near where you aimed.");
        d("edit.drop-blocked", "<red>You cannot drop items while editing.");
        d("edit.tool-locked", "<red>Editor tools stay in your inventory.");
        d("edit.status", "<aqua>Editing <white>{map}</white> <dark_gray>|</dark_gray> <gray>Path <yellow>{path}</yellow>: "
                + "<white>{entrances}</white> in, <white>{points}</white> points, <white>{exits}</white> out "
                + "<dark_gray>|</dark_gray> <gray>Pads: <white>{placements}</white>");
        d("edit.status-unsaved", "<aqua>Editing <white>{map}</white> <dark_gray>|</dark_gray> <gray>Path <yellow>{path}</yellow>: "
                + "<white>{entrances}</white> in, <white>{points}</white> points, <white>{exits}</white> out "
                + "<dark_gray>|</dark_gray> <gray>Pads: <white>{placements}</white> <dark_gray>|</dark_gray> <yellow>Unsaved");
    }

    private static void d(String key, String value) {
        DEFAULTS.put(key, value);
    }

    public Messages(OpenTD plugin) {
        super("messages.yml", plugin, false);
    }

    @Override
    public void init() {
        DEFAULTS.forEach(this::getOrSetDefault);
    }

    /** The raw MiniMessage text at {@code key} with placeholders applied. */
    public String raw(String key, Object... placeholders) {
        String fallback = DEFAULTS.getOrDefault(key, key);
        String template = getOrSetDefault(key, fallback);
        if (template == null || template.isEmpty()) {
            return "";
        }
        String prefix = getOrSetDefault("prefix", DEFAULTS.get("prefix"));
        return Text.apply(template.replace("{prefix}", prefix == null ? "" : prefix), placeholders);
    }

    public Component get(String key, Object... placeholders) {
        return Text.mm(raw(key, placeholders));
    }

    public void send(Audience audience, String key, Object... placeholders) {
        String text = raw(key, placeholders);
        if (audience != null && !text.isEmpty()) {
            audience.sendMessage(Text.mm(text));
        }
    }

    public void actionBar(Audience audience, String key, Object... placeholders) {
        String text = raw(key, placeholders);
        if (audience != null && !text.isEmpty()) {
            audience.sendActionBar(Text.mm(text));
        }
    }

    public void title(Audience audience, String titleKey, String subtitleKey, Title.Times times, Object... placeholders) {
        if (audience == null) {
            return;
        }
        Component title = titleKey == null ? Component.empty() : get(titleKey, placeholders);
        Component subtitle = subtitleKey == null ? Component.empty() : get(subtitleKey, placeholders);
        audience.showTitle(Title.title(title, subtitle, times));
    }
}
