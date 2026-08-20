package org.hypecode;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class HypeCodeItems extends JavaPlugin {

    private NamespacedKey customItemKey;

    @Override
    public void onEnable() {
        // Plugin startup logic
        getLogger().info("HypeCodeItems has been enabled!");

        // Initialize NamespacedKey for custom item identification
        customItemKey = new NamespacedKey(this, "custom_item_id");

        // Register command executor
        if (this.getCommand("hypecode-items") != null) {
            this.getCommand("hypecode-items").setExecutor(this);
            this.getCommand("hypecode-items").setTabCompleter(this);
        } else {
            getLogger().warning("Command 'hypecode-items' not found in plugin.yml!");
        }
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        getLogger().info("HypeCodeItems has been disabled!");
    }

    /**
     * Creates the custom HypeCode Sword item.
     * @return The custom ItemStack.
     */
    public ItemStack createHypeCodeSword() {
        ItemStack customSword = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta meta = customSword.getItemMeta();

        if (meta != null) {
            // Set custom display name using Adventure components
            meta.displayName(Component.text("Miecz HypeCode").color(NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD));

            // Add lore
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("\u00A77Potężny miecz stworzony przez HypeCode.").color(NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("\u00A77Przesiąknięty mocą kodowania!").color(NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);

            // Add a custom persistent data tag to identify this item as 'HypeCode Sword'
            meta.getPersistentDataContainer().set(customItemKey, PersistentDataType.STRING, "HYPECODE_SWORD");

            customSword.setItemMeta(meta);
        }
        return customSword;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("hypecode-items")) {
            return false;
        }

        if (args.length > 0) {
            if (args[0].equalsIgnoreCase("give")) {
                if (!sender.hasPermission("hypecodeitems.give")) {
                    sender.sendMessage(Component.text("Nie masz uprawnień do użycia tej komendy.").color(NamedTextColor.RED));
                    return true;
                }

                Player targetPlayer;
                if (args.length > 1) {
                    // /hypecode-items give <player>
                    targetPlayer = Bukkit.getPlayer(args[1]);
                    if (targetPlayer == null) {
                        sender.sendMessage(Component.text("Gracz " + args[1] + " nie jest online.").color(NamedTextColor.RED));
                        return true;
                    }
                } else {
                    // /hypecode-items give (to self)
                    if (sender instanceof Player) {
                        targetPlayer = (Player) sender;
                    } else {
                        sender.sendMessage(Component.text("Musisz podać nazwę gracza, gdy używasz tej komendy z konsoli.").color(NamedTextColor.RED));
                        return true;
                    }
                }

                // Give the custom item
                ItemStack customSword = createHypeCodeSword();
                targetPlayer.getInventory().addItem(customSword);
                targetPlayer.sendMessage(Component.text("Otrzymałeś " + customSword.getItemMeta().displayName().insertion() + "!").color(NamedTextColor.GREEN));
                if (!sender.equals(targetPlayer)) {
                    sender.sendMessage(Component.text("Dałeś " + customSword.getItemMeta().displayName().insertion() + " graczowi " + targetPlayer.getName() + ".").color(NamedTextColor.GREEN));
                }
                return true;
            } else {
                sender.sendMessage(Component.text("Nieznane użycie: /hypecode-items [give]").color(NamedTextColor.RED));
                return false;
            }
        }

        // Default help message
        sender.sendMessage(Component.text("\\u00A7aUżycie: /hypecode-items give [gracz]").color(NamedTextColor.YELLOW));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("hypecode-items")) {
            return Collections.emptyList();
        }

        if (args.length == 1) {
            // /hypecode-items <tab>
            List<String> completions = new ArrayList<>();
            if ("give".startsWith(args[0].toLowerCase())) {
                completions.add("give");
            }
            return completions;
        } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            // /hypecode-items give <tab>
            List<String> playerNames = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase().startsWith(args[1].toLowerCase())) {
                    playerNames.add(player.getName());
                }
            }
            return playerNames;
        }
        return Collections.emptyList();
    }
}
