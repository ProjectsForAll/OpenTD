package gg.drak.tacotd.util;

import java.util.Base64;
import lombok.experimental.UtilityClass;
import org.bukkit.inventory.ItemStack;

/**
 * Inventories as text: Base64 of Paper's {@code serializeItemsAsBytes}, which records the data
 * version so stored items survive a server upgrade. Stashes and kits both use it.
 */
@UtilityClass
public class Items {
    public static String encode(ItemStack[] contents) {
        ItemStack[] copy = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            copy[i] = item == null || item.getType().isAir() ? ItemStack.empty() : item;
        }
        return Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(copy));
    }

    /** {@code size} slots read from {@code base64}; empty slots, and slots past what was stored, are null. */
    public static ItemStack[] decode(String base64, int size) {
        ItemStack[] out = new ItemStack[size];
        if (base64 == null || base64.isEmpty()) {
            return out;
        }
        ItemStack[] stored = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(base64));
        for (int i = 0; i < Math.min(size, stored.length); i++) {
            out[i] = stored[i] == null || stored[i].getType().isAir() ? null : stored[i];
        }
        return out;
    }

    /** A deep copy, so changes to one array's items never reach the other's. */
    public static ItemStack[] copy(ItemStack[] contents) {
        ItemStack[] out = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            out[i] = contents[i] == null ? null : contents[i].clone();
        }
        return out;
    }
}
