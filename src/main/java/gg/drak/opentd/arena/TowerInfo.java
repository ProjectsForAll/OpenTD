package gg.drak.opentd.arena;

import gg.drak.opentd.gui.Buttons;
import gg.drak.opentd.tower.HitType;
import gg.drak.opentd.tower.TowerType;
import gg.drak.opentd.util.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.experimental.UtilityClass;

/** A tower's stats as menu lore. */
@UtilityClass
public class TowerInfo {
    public static List<String> lore(TowerType tower) {
        List<String> lore = new ArrayList<>();
        for (String line : tower.getDescription()) {
            lore.add("<gray>" + line);
        }
        if (!lore.isEmpty()) {
            lore.add("");
        }
        lore.add(Buttons.line("<gold>", "Cost", "$" + tower.getCost()));
        lore.add(Buttons.line("<gold>", "Damage", format(tower.getAmount())
                + (tower.isPulse() ? " every " + tower.getPulseRate() + "ms for " + tower.getPulseTotal() + "ms" : "")));
        lore.add(Buttons.line("<gold>", "Fire rate", format(1000D / tower.getCooldown()) + "/s"));
        lore.add(Buttons.line("<gold>", "Range", format(tower.getRange())));
        lore.add(Buttons.line("<gold>", "Hits", tower.getHitType() == HitType.SPLASH
                ? "splash (" + format(tower.getSplashRadius()) + " blocks)" : "single target"));
        lore.add(Buttons.line("<gold>", "Targets", Text.pretty(tower.getEffectType().name())));
        if (tower.isSlow()) {
            lore.add(Buttons.line("<gold>", "Slows", Math.round(tower.getSlowPercent() * 100) + "% for " + tower.getSlowDuration() + "ms"));
        }
        if (tower.isBuff()) {
            String target = describe(tower.getBuffType(), "any type") + ", " + describe(tower.getBuffModifier(), "any modifier");
            lore.add(Buttons.line("<gold>", "Bonus", "x" + format(tower.getBuffPercent()) + " vs " + target));
        }
        return lore;
    }

    private static String describe(String value, String any) {
        return value == null || value.isBlank() || value.equalsIgnoreCase("ANY") ? any : Text.pretty(value.toUpperCase(Locale.ROOT));
    }

    private static String format(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.2f", value);
    }
}
