package com.kodari.deathdroploot.listeners;

import com.kodari.deathdroploot.DeathDropLootPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class GUIListener implements Listener {

    private final DeathDropLootPlugin plugin;

    public GUIListener(DeathDropLootPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();

        if (event.getView().title().equals(Component.text("Dodaj Przedmioty do Zachowania"))) {
            event.setCancelled(true); // Cancel all clicks in this custom GUI

            ItemStack clickedItem = event.getCurrentItem();
            if (clickedItem == null || clickedItem.getType().isAir()) return;

            List<ItemStack> configuredItems = plugin.getConfiguredPlayerItems()
                    .computeIfAbsent(player.getUniqueId(), k -> new ArrayList<>());

            if (event.getClickedInventory() == player.getInventory()) {
                // Clicked an item in player's inventory to add it to the configured items
                if (configuredItems.size() < 2) {
                    configuredItems.add(clickedItem.clone());
                    player.sendMessage(Component.text("Dodano " + clickedItem.getType().name() + " do listy przedmiotów do zachowania.", NamedTextColor.GREEN));
                    player.getOpenInventory().getTopInventory().addItem(clickedItem.clone()); // Add to GUI
                } else {
                    player.sendMessage(Component.text("Możesz zachować maksymalnie 2 przedmioty.", NamedTextColor.RED));
                }
            } else if (event.getClickedInventory() == event.getInventory()) {
                // Clicked an item in the custom GUI to remove it
                ItemStack itemToRemove = clickedItem;
                configuredItems.removeIf(item -> item.isSimilar(itemToRemove)); // Remove the first similar item
                event.getClickedInventory().removeItem(itemToRemove); // Remove from GUI
                player.sendMessage(Component.text("Usunięto " + clickedItem.getType().name() + " z listy przedmiotów do zachowania.", NamedTextColor.YELLOW));
            }
            plugin.saveConfiguredItems(); // Save changes immediately
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player)) return;
        Player player = (Player) event.getPlayer();

        if (event.getView().title().equals(Component.text("Dodaj Przedmioty do Zachowania"))) {
            // The items are already saved on click, no need to re-save here.
            // This could be used for other cleanup if needed.
        }
    }
}
