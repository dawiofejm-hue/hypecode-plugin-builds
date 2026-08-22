package pl.hypecode.caseplugin.util;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.hypecode.caseplugin.model.CaseModel;

import java.util.ArrayList;
import java.util.List;

public final class ChatUtil {
    public static final String PREFIX = color("&5&lHYPE&f&lCODE &8» &r");

    private ChatUtil() {}

    public static String color(String text) {
        if (text == null) return "";
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public static List<String> color(List<String> lines) {
        if (lines == null) return new ArrayList<>();
        List<String> colored = new ArrayList<>();
        for (String line : lines) {
            colored.add(color(line));
        }
        return colored;
    }

    public static String prefixed(String text) {
        return PREFIX + color(text);
    }

    public static String getItemDisplayName(ItemStack item) {
        if (item == null) return "&7Nic";
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return item.getItemMeta().getDisplayName();
        }
        String name = item.getType().name().toLowerCase().replace('_', ' ');
        return "&e" + name;
    }

    public static void sendRewardMessage(Player player, CaseModel crate, ItemStack won) {
        String itemName = getItemDisplayName(won);
        if (won.getAmount() > 1 && (!won.hasItemMeta() || !won.getItemMeta().hasDisplayName())) {
            itemName = itemName + " &7(x" + won.getAmount() + ")";
        }

        player.sendMessage(color("&a» &fTwoja wygrana: " + itemName + "&f!"));
        Bukkit.broadcastMessage(color("&8» &fGracz &f" + player.getName() + " &fwylosował " + itemName + " &fze skrzynki &a" + crate.getId() + "&f!"));
    }
}
