package gg.drak.opentd.commands;

import gg.drak.opentd.arena.ArenaInstance;
import gg.drak.opentd.arena.GameType;
import gg.drak.opentd.edit.EditInstance;
import gg.drak.opentd.edit.EditTools;
import gg.drak.opentd.enemy.EnemyType;
import gg.drak.opentd.map.MapRegistry;
import gg.drak.opentd.map.TDMap;
import gg.drak.opentd.party.Party;
import gg.drak.opentd.tower.TowerType;
import gg.drak.opentd.util.Text;
import host.plas.bou.commands.CommandContext;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * {@code /opentd} ({@code /td}): playing maps, and every admin subcommand under
 * {@code /td admin}. Admin subcommands are gated by {@code opentd.admin.<group>}.
 */
public final class OpenTDCommand extends BaseCommand {
    public static final String ADMIN_NODE = "opentd.admin.";

    private static final List<String> PLAYER_SUBCOMMANDS = List.of("list", "play", "join", "leave", "start", "spawn", "party", "help");
    private static final List<String> PARTY_SUBCOMMANDS = List.of(
            "info", "create", "invite", "accept", "deny", "leave", "kick", "promote", "disband", "chat", "help");
    private static final String PARTY_USAGE = "/td party (info|create|invite <player>|accept (<player>)|deny (<player>)"
            + "|leave|kick <player>|promote <player>|disband|chat <message>|help)";
    private static final List<String> ADMIN_SUBCOMMANDS = List.of(
            "help", "create", "edit", "save", "exit", "discard", "name", "description", "path", "placement",
            "delete", "enable", "disable", "set", "info", "list", "towers", "enemies", "waves", "games",
            "end", "set-main-spawn", "reload");
    private static final List<String> SETTINGS = List.of("name", "description", "time", "lives", "money", "waves", "max-players");

    public OpenTDCommand() {
        super("opentd", "opentd.play");
    }

    /** The permission group of an admin subcommand. */
    private static String group(String subcommand) {
        switch (subcommand) {
            case "create":
            case "edit":
            case "save":
            case "exit":
            case "discard":
            case "name":
            case "description":
            case "path":
            case "placement":
                return "edit";
            case "delete":
            case "enable":
            case "disable":
            case "set":
                return "manage";
            case "info":
            case "list":
            case "towers":
            case "enemies":
            case "waves":
            case "games":
            case "help":
                return "info";
            case "end":
                return "end";
            case "set-main-spawn":
                return "set-main-spawn";
            case "reload":
                return "reload";
            default:
                return null;
        }
    }

    private static boolean can(CommandSender sender, String subcommand) {
        String group = group(subcommand);
        return group != null && sender.hasPermission(ADMIN_NODE + group);
    }

    private static boolean anyAdmin(CommandSender sender) {
        for (String subcommand : ADMIN_SUBCOMMANDS) {
            if (can(sender, subcommand)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void execute(CommandContext ctx) {
        String sub = arg(ctx, 0).toLowerCase(Locale.ROOT);
        switch (sub) {
            case "":
            case "help":
                msg(ctx, "help.player");
                if (anyAdmin(ctx.getCommandSender())) {
                    msg(ctx, "help.admin-hint");
                }
                break;
            case "list":
                list(ctx);
                break;
            case "play":
                play(ctx);
                break;
            case "join":
                join(ctx);
                break;
            case "leave":
                leave(ctx);
                break;
            case "start": {
                Player player = player(ctx);
                if (player != null) {
                    plugin.getArenas().startWave(player);
                }
                break;
            }
            case "spawn": {
                Player player = player(ctx);
                if (player == null) {
                    break;
                }
                plugin.getArenas().leave(player, false);
                if (plugin.getEditor().isEditing(player)) {
                    plugin.getEditor().exit(player);
                }
                plugin.getPassage().allow(player);
                try {
                    player.teleport(plugin.getMainSpawn().location());
                } finally {
                    plugin.getPassage().done(player);
                }
                msg(ctx, "main-spawn.teleported");
                break;
            }
            case "party":
                party(ctx);
                break;
            case "admin":
                admin(ctx);
                break;
            default:
                usage(ctx, "/td (list|play <map> (type)|join <player>|leave|start|spawn|party <subcommand>|help|admin <subcommand>)");
                break;
        }
    }

    // ---- players ------------------------------------------------------------------------

    private void list(CommandContext ctx) {
        List<String> entries = new ArrayList<>();
        for (TDMap map : plugin.getMaps().all()) {
            if (map.isPlayable()) {
                entries.add(plugin.getMessages().raw("map.list-entry", "id", map.getId(), "name", Text.raw(map.getName()),
                        "description", Text.raw(map.getDescription().isEmpty() ? "<gray>No description" : map.getDescription()),
                        "max", map.getMaxPlayers()));
            }
        }
        if (entries.isEmpty()) {
            msg(ctx, "map.list-empty");
        } else {
            msg(ctx, "map.list", "maps", Text.raw(String.join("<gray>, ", entries)));
        }
    }

    private void play(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        if (args(ctx) < 2) {
            usage(ctx, "/td play <map> (type)");
            return;
        }
        TDMap map = plugin.getMaps().get(arg(ctx, 1));
        if (map == null) {
            msg(ctx, "map.unknown", "map", arg(ctx, 1));
            return;
        }
        GameType type = args(ctx) >= 3 ? GameType.parse(arg(ctx, 2)) : GameType.NORMAL;
        if (type == null) {
            msg(ctx, "game.unknown-type", "type", arg(ctx, 2), "types", String.join(", ", GameType.ids()));
            return;
        }
        Party party = plugin.getParties().partyOf(player);
        if (party != null && !party.isLeader(player.getUniqueId())) {
            msg(ctx, "party.only-leader-plays");
            return;
        }
        plugin.getArenas().play(player, map, type, plugin.getParties().others(player));
    }

    private void join(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        if (args(ctx) < 2) {
            usage(ctx, "/td join <player>");
            return;
        }
        Player host = online(ctx, arg(ctx, 1));
        if (host != null) {
            plugin.getArenas().join(player, host);
        }
    }

    private void leave(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        if (plugin.getEditor().isEditing(player)) {
            plugin.getEditor().exit(player);
            return;
        }
        plugin.getArenas().leave(player, true);
    }

    private void party(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        String sub = arg(ctx, 1).toLowerCase(Locale.ROOT);
        switch (sub) {
            case "":
            case "info":
                plugin.getParties().info(player);
                break;
            case "create":
                plugin.getParties().create(player);
                break;
            case "invite": {
                if (args(ctx) < 3) {
                    usage(ctx, "/td party invite <player>");
                    break;
                }
                Player target = online(ctx, arg(ctx, 2));
                if (target != null) {
                    plugin.getParties().invite(player, target);
                }
                break;
            }
            case "accept":
                plugin.getParties().accept(player, arg(ctx, 2));
                break;
            case "deny":
                plugin.getParties().deny(player, arg(ctx, 2));
                break;
            case "leave":
                plugin.getParties().leave(player);
                break;
            case "kick":
            case "promote":
                if (args(ctx) < 3) {
                    usage(ctx, "/td party " + sub + " <player>");
                } else if (sub.equals("kick")) {
                    plugin.getParties().kick(player, arg(ctx, 2));
                } else {
                    plugin.getParties().promote(player, arg(ctx, 2));
                }
                break;
            case "disband":
                plugin.getParties().disband(player);
                break;
            case "chat":
                if (args(ctx) < 3) {
                    usage(ctx, "/td party chat <message>");
                } else {
                    plugin.getParties().chat(player, rest(ctx, 2));
                }
                break;
            case "help":
                msg(ctx, "help.party");
                break;
            default:
                usage(ctx, PARTY_USAGE);
                break;
        }
    }

    // ---- admins -------------------------------------------------------------------------

    private void admin(CommandContext ctx) {
        CommandSender sender = ctx.getCommandSender();
        String sub = arg(ctx, 1).toLowerCase(Locale.ROOT);
        if (sub.isEmpty()) {
            sub = "help";
        }
        if (group(sub) == null) {
            usage(ctx, "/td admin help");
            return;
        }
        if (!can(sender, sub)) {
            msg(ctx, "general.no-permission");
            return;
        }
        switch (sub) {
            case "help":
                msg(ctx, "help.admin");
                break;
            case "create":
                create(ctx);
                break;
            case "edit":
                edit(ctx);
                break;
            case "save": {
                Player player = player(ctx);
                if (player != null) {
                    plugin.getEditor().save(player, false);
                }
                break;
            }
            case "exit":
            case "discard": {
                Player player = player(ctx);
                if (player != null) {
                    plugin.getEditor().exit(player);
                }
                break;
            }
            case "name":
            case "description":
                draft(ctx, sub);
                break;
            case "path":
                path(ctx);
                break;
            case "placement": {
                Player player = player(ctx);
                if (player == null) {
                    break;
                }
                if (!plugin.getEditor().isEditing(player)) {
                    msg(ctx, "edit.not-editing");
                    break;
                }
                player.getInventory().addItem(EditTools.placementBlock());
                break;
            }
            case "delete":
                delete(ctx);
                break;
            case "enable":
            case "disable":
                toggle(ctx, sub.equals("enable"));
                break;
            case "set":
                set(ctx);
                break;
            case "info":
                info(ctx);
                break;
            case "list": {
                List<String> ids = new ArrayList<>();
                for (TDMap map : plugin.getMaps().all()) {
                    ids.add((map.isPlayable() ? "<green>" : map.isEnabled() ? "<yellow>" : "<gray>") + map.getId());
                }
                msg(ctx, "admin.list", "maps", Text.raw(ids.isEmpty() ? "<gray>none" : String.join("<dark_gray>, ", ids)));
                break;
            }
            case "towers": {
                List<String> ids = new ArrayList<>();
                for (TowerType tower : plugin.getTowers().all()) {
                    ids.add(tower.getId() + " ($" + tower.getCost() + (tower.isBuyable() ? "" : ", upgrade") + ")");
                }
                msg(ctx, "admin.towers", "towers", String.join(", ", ids));
                break;
            }
            case "enemies": {
                List<String> ids = new ArrayList<>();
                for (EnemyType enemy : plugin.getEnemies().all()) {
                    ids.add(enemy.getId());
                }
                msg(ctx, "admin.enemies", "enemies", String.join(", ", ids));
                break;
            }
            case "waves":
                msg(ctx, "admin.waves", "waves", String.join(", ", plugin.getWaves().ids()));
                break;
            case "games":
                games(ctx);
                break;
            case "end":
                end(ctx);
                break;
            case "set-main-spawn": {
                Player player = player(ctx);
                if (player == null) {
                    break;
                }
                if (plugin.getTdWorld().contains(player.getWorld())) {
                    msg(ctx, "main-spawn.not-here");
                    break;
                }
                plugin.getMainSpawn().set(player.getLocation());
                msg(ctx, "main-spawn.set");
                break;
            }
            case "reload":
                plugin.reloadAll();
                msg(ctx, "general.reloaded");
                break;
            default:
                break;
        }
    }

    private TDMap map(CommandContext ctx, int index, String usage) {
        if (args(ctx) <= index) {
            usage(ctx, usage);
            return null;
        }
        TDMap map = plugin.getMaps().get(arg(ctx, index));
        if (map == null) {
            msg(ctx, "map.unknown", "map", arg(ctx, index));
        }
        return map;
    }

    private void create(CommandContext ctx) {
        if (args(ctx) < 3) {
            usage(ctx, "/td admin create <map>");
            return;
        }
        String id = arg(ctx, 2).toLowerCase(Locale.ROOT);
        if (!MapRegistry.validId(id)) {
            msg(ctx, "admin.bad-id", "map", id);
            return;
        }
        if (plugin.getMaps().get(id) != null) {
            msg(ctx, "admin.exists", "map", id);
            return;
        }
        TDMap map;
        try {
            map = plugin.getMaps().create(id);
        } catch (IOException | IllegalArgumentException exception) {
            plugin.logSevere("Could not create map " + id, exception);
            msg(ctx, "general.error");
            return;
        }
        msg(ctx, "admin.created", "map", id);
        // A player making a map goes straight into a blank edit instance of it.
        if (ctx.getCommandSender() instanceof Player) {
            plugin.getEditor().enter((Player) ctx.getCommandSender(), map);
        }
    }

    private void edit(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        if (args(ctx) < 3) {
            usage(ctx, "/td admin edit <map>");
            return;
        }
        String id = arg(ctx, 2).toLowerCase(Locale.ROOT);
        TDMap map = plugin.getMaps().get(id);
        if (map == null) {
            create(ctx);
            return;
        }
        plugin.getEditor().enter(player, map);
    }

    private void draft(CommandContext ctx, String what) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        if (args(ctx) < 3) {
            usage(ctx, "/td admin " + what + " <text>");
            return;
        }
        String text = rest(ctx, 2);
        if (what.equals("name")) {
            plugin.getEditor().setName(player, text);
        } else {
            plugin.getEditor().setDescription(player, text);
        }
    }

    private void path(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        EditInstance session = plugin.getEditor().session(player);
        if (session == null) {
            msg(ctx, "edit.not-editing");
            return;
        }
        if (args(ctx) < 3) {
            List<String> ids = new ArrayList<>(session.getPaths().keySet());
            msg(ctx, "edit.path-list", "path", session.getCurrentPath(), "paths", ids.isEmpty() ? "none" : String.join(", ", ids));
            return;
        }
        if (arg(ctx, 2).equalsIgnoreCase("delete")) {
            if (args(ctx) < 4) {
                usage(ctx, "/td admin path delete <id>");
                return;
            }
            plugin.getEditor().deletePath(player, arg(ctx, 3).toLowerCase(Locale.ROOT));
            return;
        }
        plugin.getEditor().selectPath(player, arg(ctx, 2).toLowerCase(Locale.ROOT));
    }

    private void delete(CommandContext ctx) {
        TDMap map = map(ctx, 2, "/td admin delete <map>");
        if (map == null) {
            return;
        }
        if (plugin.getEditor().sessionFor(map) != null) {
            msg(ctx, "admin.in-edit", "map", map.getId());
            return;
        }
        try {
            plugin.getMaps().delete(map);
        } catch (IOException exception) {
            plugin.logSevere("Could not delete map " + map.getId(), exception);
            msg(ctx, "general.error");
            return;
        }
        msg(ctx, "admin.deleted", "map", map.getId());
    }

    private void toggle(CommandContext ctx, boolean enable) {
        TDMap map = map(ctx, 2, "/td admin " + (enable ? "enable" : "disable") + " <map>");
        if (map == null) {
            return;
        }
        map.setEnabled(enable);
        if (!saveMap(ctx, map)) {
            return;
        }
        msg(ctx, enable ? "admin.enabled" : "admin.disabled", "map", map.getId());
        if (enable && !map.missing().isEmpty()) {
            msg(ctx, "admin.not-ready", "map", map.getId(), "missing", String.join(", ", map.missing()));
        }
    }

    private boolean saveMap(CommandContext ctx, TDMap map) {
        try {
            map.save();
            return true;
        } catch (IOException exception) {
            plugin.logSevere("Could not save map " + map.getId(), exception);
            msg(ctx, "general.error");
            return false;
        }
    }

    private void set(CommandContext ctx) {
        String usage = "/td admin set <map> <" + String.join("|", SETTINGS) + "> <value>";
        TDMap map = map(ctx, 2, usage);
        if (map == null) {
            return;
        }
        if (args(ctx) < 5) {
            usage(ctx, usage);
            return;
        }
        String setting = arg(ctx, 3).toLowerCase(Locale.ROOT);
        String value = rest(ctx, 4);
        EditInstance session = plugin.getEditor().sessionFor(map);
        switch (setting) {
            case "name":
                map.setName(value);
                if (session != null) {
                    session.setName(value);
                }
                break;
            case "description":
                map.setDescription(value);
                if (session != null) {
                    session.setDescription(value);
                }
                break;
            case "waves":
                if (plugin.getWaves().get(value) == null) {
                    msg(ctx, "admin.unknown-waves", "waves", value, "sets", String.join(", ", plugin.getWaves().ids()));
                    return;
                }
                map.setWaveSet(value.toLowerCase(Locale.ROOT));
                break;
            case "time":
            case "lives":
            case "money":
            case "max-players": {
                Integer number = number(ctx, value);
                if (number == null) {
                    return;
                }
                if (setting.equals("time")) {
                    map.setVisibleTime(Math.floorMod(number, 24000));
                } else if (setting.equals("lives")) {
                    map.setLives(Math.max(1, number));
                } else if (setting.equals("money")) {
                    map.setStartingMoney(Math.max(0, number));
                } else {
                    map.setMaxPlayers(Math.max(1, number));
                }
                break;
            }
            default:
                usage(ctx, usage);
                return;
        }
        if (saveMap(ctx, map)) {
            msg(ctx, "admin.set", "map", map.getId(), "setting", setting, "value", value);
        }
    }

    private void info(CommandContext ctx) {
        TDMap map = map(ctx, 2, "/td admin info <map>");
        if (map == null) {
            return;
        }
        int entrances = 0;
        int exits = 0;
        for (gg.drak.opentd.map.MapPath path : map.getPaths().values()) {
            entrances += path.getEntrances().size();
            exits += path.getExits().size();
        }
        List<String> missing = map.missing();
        msg(ctx, "admin.info", "map", map.getId(), "name", Text.raw(map.getName()),
                "description", Text.raw(map.getDescription().isEmpty() ? "<gray>none" : map.getDescription()),
                "state", map.isPlayable() ? "<green>playable" : map.isEnabled() ? "<yellow>enabled, not ready" : "<gray>disabled",
                "size", map.getSizeX() + " x " + map.getSizeY() + " x " + map.getSizeZ(),
                "paths", map.getPaths().size(), "entrances", entrances, "exits", exits,
                "placements", map.getPlacements().size(), "time", map.getVisibleTime(), "lives", map.getLives(),
                "money", map.getStartingMoney(), "waves", map.getWaveSet(), "max", map.getMaxPlayers(),
                "missing", missing.isEmpty() ? "nothing" : String.join(", ", missing));
    }

    private void games(CommandContext ctx) {
        List<String> lines = new ArrayList<>();
        for (ArenaInstance game : plugin.getArenas().all()) {
            lines.add(plugin.getArenas().describe(game));
        }
        for (EditInstance session : plugin.getEditor().all()) {
            org.bukkit.entity.Player editor = org.bukkit.Bukkit.getPlayer(session.getEditor());
            lines.add(session.label() + " (" + (editor == null ? "?" : editor.getName()) + ")");
        }
        msg(ctx, "admin.games", "count", lines.size(), "games", lines.isEmpty() ? "none" : String.join("; ", lines));
    }

    private void end(CommandContext ctx) {
        if (args(ctx) < 3) {
            usage(ctx, "/td admin end <player>");
            return;
        }
        Player target = online(ctx, arg(ctx, 2));
        if (target == null) {
            return;
        }
        ArenaInstance game = plugin.getArenas().gameOf(target);
        if (game == null) {
            msg(ctx, "game.host-not-playing", "player", target.getName());
            return;
        }
        plugin.getArenas().stop(game);
        msg(ctx, "admin.ended", "player", target.getName());
    }

    // ---- tab completion -----------------------------------------------------------------

    private List<String> completeParty(CommandContext ctx, int count, String last) {
        if (count == 2) {
            return filter(PARTY_SUBCOMMANDS, last);
        }
        if (count != 3 || !(ctx.getCommandSender() instanceof Player)) {
            return List.of();
        }
        Player player = (Player) ctx.getCommandSender();
        switch (arg(ctx, 1).toLowerCase(Locale.ROOT)) {
            case "invite":
                return onlineNames(last);
            case "accept":
            case "deny":
                return filter(plugin.getParties().inviters(player), last);
            case "kick":
            case "promote":
                return filter(plugin.getParties().memberNames(player), last);
            default:
                return List.of();
        }
    }

    @Override
    protected List<String> complete(CommandContext ctx) {
        CommandSender sender = ctx.getCommandSender();
        int count = args(ctx);
        String last = count == 0 ? "" : arg(ctx, count - 1);
        if (count <= 1) {
            List<String> options = new ArrayList<>(PLAYER_SUBCOMMANDS);
            if (anyAdmin(sender)) {
                options.add("admin");
            }
            return filter(options, last);
        }
        String first = arg(ctx, 0).toLowerCase(Locale.ROOT);
        if (!first.equals("admin")) {
            if (count == 2 && first.equals("play")) {
                return filter(plugin.getMaps().playableIds(), last);
            }
            if (count == 3 && first.equals("play")) {
                return filter(GameType.ids(), last);
            }
            if (count == 2 && first.equals("join")) {
                return onlineNames(last);
            }
            if (first.equals("party")) {
                return completeParty(ctx, count, last);
            }
            return List.of();
        }
        if (count == 2) {
            List<String> options = new ArrayList<>();
            for (String subcommand : ADMIN_SUBCOMMANDS) {
                if (can(sender, subcommand)) {
                    options.add(subcommand);
                }
            }
            return filter(options, last);
        }
        String sub = arg(ctx, 1).toLowerCase(Locale.ROOT);
        if (!can(sender, sub)) {
            return List.of();
        }
        switch (sub) {
            case "edit":
            case "delete":
            case "enable":
            case "disable":
            case "info":
                return count == 3 ? filter(plugin.getMaps().ids(), last) : List.of();
            case "set":
                if (count == 3) {
                    return filter(plugin.getMaps().ids(), last);
                }
                if (count == 4) {
                    return filter(SETTINGS, last);
                }
                if (count == 5 && arg(ctx, 3).equalsIgnoreCase("waves")) {
                    return filter(plugin.getWaves().ids(), last);
                }
                return List.of();
            case "path": {
                if (!(sender instanceof Player)) {
                    return List.of();
                }
                EditInstance session = plugin.getEditor().session((Player) sender);
                List<String> ids = session == null ? new ArrayList<>() : new ArrayList<>(session.getPaths().keySet());
                if (count == 3) {
                    ids.add("delete");
                    return filter(ids, last);
                }
                return count == 4 && arg(ctx, 2).equalsIgnoreCase("delete") ? filter(ids, last) : List.of();
            }
            case "end":
                return count == 3 ? onlineNames(last) : List.of();
            default:
                return List.of();
        }
    }
}
