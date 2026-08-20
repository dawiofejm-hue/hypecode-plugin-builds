package com.kodari.deathdroploot.commands;

import com.kodari.deathdroploot.DeathDropLootPlugin;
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

        openSelectionGUI(player);
        return true;
    }

    private void openSelectionGUI(Player player) {
        Inventory gui = Bukkit.createInventory(player, 9, Component.text("Dodaj Przedmioty do Zachowania"));

        List<ItemStack> configuredItems = plugin.getConfiguredPlayerItems().get(player.getUniqueId());
        if (configuredItems != null) {
            for (ItemStack item : configuredItems) {
                if (item != null) {
                    gui.addItem(item.clone());
                }
            }
        }

        player.openInventory(gui);
        player.sendMessage(Component.text("Otworzono GUI. Kliknij na przedmiot w swoim ekwipunku, aby go dodać do listy zachowanych (max 2). Kliknij na przedmiot w tym GUI, aby go usunąć.", NamedTextColor.YELLOW));
    }
}
