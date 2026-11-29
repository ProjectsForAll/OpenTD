package gg.drak.opentd.commands;

import host.plas.bou.commands.CommandContext;
import org.bukkit.entity.Player;

/**
 * {@code /tdpos1} and {@code /tdpos2}: set a corner of the editor's bounds selection to the
 * block they stand in, the same as clicking a block with the wand. Constructed once per name;
 * both need {@code opentd.admin.edit}.
 */
public final class PosCommand extends BaseCommand {
    private final boolean first;

    public PosCommand(String name, boolean first) {
        super(name, OpenTDCommand.ADMIN_NODE + "edit");
        this.first = first;
    }

    @Override
    protected void execute(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        if (!plugin.getEditor().isEditing(player)) {
            msg(ctx, "edit.not-editing");
            return;
        }
        if (!plugin.getEditor().setCorner(player, first, player.getLocation())) {
            msg(ctx, "edit.corner-outside");
        }
    }
}
