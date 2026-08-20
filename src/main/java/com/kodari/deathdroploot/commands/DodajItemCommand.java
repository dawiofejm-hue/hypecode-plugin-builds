package com.kodari.deathdroploot.commands;

import com.kodari.deathdroploot.DeathDropLootPlugin;
import com.kodari.deathdroploot.listeners.GUIListener;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public class DodajItemCommand implements CommandExecutor {

    private final DeathDropLootPlugin plugin;

    public DodajItemCommand(DeathDropLootPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(Component.text("Tylko gracze mogą używać tej komendy.", NamedTextColor.RED));
            return true;
        }

        Player player = (Player) sender;

        if (!player.hasPermission("deathdroploot.dodajitem")) {
            player.sendMessage(Component.text("Nie masz uprawnień do użycia tej komendy.", NamedTextColor.RED));
            return true;
        }

        // Create the GUI inventory
        Inventory gui = Bukkit.createInventory(null, 27, GUIListener.getGuiTitle());

        // Load existing configured items for the player and place them in the GUI
        List<ItemStack> playerItems = plugin.getConfiguredPlayerItems().get(player.getUniqueId());
        if (playerItems != null) {
            for (ItemStack item : playerItems) {
                if (item != null && !item.getType().isAir()) {
                    gui.addItem(item.clone());
                }
            }
        }

        player.openInventory(gui);
        player.sendMessage(Component.text("Otworzono GUI do konfiguracji przedmiotów zachowanych po śmierci.", NamedTextColor.GREEN));

        return true;
    }
}
