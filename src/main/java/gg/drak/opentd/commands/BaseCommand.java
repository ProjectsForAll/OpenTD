package gg.drak.opentd.commands;

import gg.drak.opentd.OpenTD;
import host.plas.bou.commands.CommandContext;
import host.plas.bou.commands.SimplifiedCommand;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentSkipListSet;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Base class for every OpenTD command.
 *
 * <p>BOU binds the executor in the constructor by looking the name up in {@code plugin.yml},
 * so each subclass must be declared there and constructed once per enable.
 */
public abstract class BaseCommand extends SimplifiedCommand {
    protected final OpenTD plugin = OpenTD.getInstance();
    private final String permission;

    protected BaseCommand(String name, String permission) {
        super(name, OpenTD.getInstance());
        this.permission = permission;
    }

    protected abstract void execute(CommandContext ctx);

    protected List<String> complete(CommandContext ctx) {
        return List.of();
    }

    @Override
    public final boolean command(CommandContext ctx) {
        if (permission != null && !ctx.getCommandSender().hasPermission(permission)) {
            msg(ctx, "general.no-permission");
            return true;
        }
        try {
            execute(ctx);
        } catch (Throwable throwable) {
            plugin.logSevere("Command /" + getCommandName() + " failed", throwable);
            msg(ctx, "general.error");
        }
        return true;
    }

    @Override
    public final ConcurrentSkipListSet<String> tabComplete(CommandContext ctx) {
        if (permission != null && !ctx.getCommandSender().hasPermission(permission)) {
            return new ConcurrentSkipListSet<>();
        }
        try {
            return new ConcurrentSkipListSet<>(complete(ctx));
        } catch (Throwable throwable) {
            return new ConcurrentSkipListSet<>();
        }
    }

    // ---- helpers ------------------------------------------------------------------------

    protected void msg(CommandContext ctx, String key, Object... placeholders) {
        plugin.getMessages().send(ctx.getCommandSender(), key, placeholders);
    }

    protected void usage(CommandContext ctx, String usage) {
        msg(ctx, "general.usage", "usage", usage);
    }

    /** The sending player, or null after telling a console sender it must be a player. */
    protected Player player(CommandContext ctx) {
        if (ctx.getCommandSender() instanceof Player) {
            return (Player) ctx.getCommandSender();
        }
        msg(ctx, "general.players-only");
        return null;
    }

    protected static String arg(CommandContext ctx, int index) {
        return index < ctx.getArgCount() ? ctx.getStringArg(index) : "";
    }

    protected static int args(CommandContext ctx) {
        return ctx.getArgCount();
    }

    /** Arguments from {@code from} on, joined with spaces. */
    protected static String rest(CommandContext ctx, int from) {
        StringBuilder out = new StringBuilder();
        for (int i = from; i < args(ctx); i++) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(arg(ctx, i));
        }
        return out.toString();
    }

    protected Player online(CommandContext ctx, String name) {
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            msg(ctx, "general.unknown-player", "player", name);
        }
        return target;
    }

    /** {@code text} as a whole number, or null after telling the sender it is not one. */
    protected Integer number(CommandContext ctx, String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException exception) {
            msg(ctx, "general.bad-number", "value", text);
            return null;
        }
    }

    protected static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.add(option);
            }
        }
        return out;
    }

    protected static List<String> onlineNames(String prefix) {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return filter(names, prefix);
    }
}
