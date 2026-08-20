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
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

public class GUIListener implements Listener {

    private final DeathDropLootPlugin plugin;
    private static final Component GUI_TITLE = Component.text("Przedmioty zachowane po śmierci", NamedTextColor.DARK_AQUA);

    public GUIListener(DeathDropLootPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();

        // Check if the clicked inventory is our custom GUI based on its title (Adventure Component)
        if (event.getView().title().equals(GUI_TITLE)) {
            event.setCancelled(true); // Prevent players from taking items directly

            // Allow moving items from player inventory to the GUI inventory
            if (event.getClickedInventory() == player.getInventory()) {
                ItemStack clickedItem = event.getCurrentItem();
                if (clickedItem != null && !clickedItem.getType().isAir()) {
                    Inventory guiInventory = event.getView().getTopInventory();
                    // Check if there is space in the GUI inventory
                    if (guiInventory.firstEmpty() != -1) {
                        guiInventory.addItem(clickedItem.clone()); // Add a copy to GUI
                        player.getInventory().removeItem(clickedItem); // Remove original from player inventory
                    } else {
                        player.sendMessage(Component.text("Brak miejsca w GUI!", NamedTextColor.RED));
                    }
                }
            } else if (event.getClickedInventory() == event.getView().getTopInventory()) {
                // Allow removing items from GUI back to player inventory
                ItemStack clickedItem = event.getCurrentItem();
                if (clickedItem != null && !clickedItem.getType().isAir()) {
                    event.getClickedInventory().removeItem(clickedItem); // Remove from GUI
                    player.getInventory().addItem(clickedItem); // Add back to player inventory
                }
            }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player)) return;
        Player player = (Player) event.getPlayer();

        if (event.getView().title().equals(GUI_TITLE)) {
            Inventory guiInventory = event.getInventory();
            List<ItemStack> itemsToSave = new ArrayList<>();

            // Collect all items from the GUI inventory
            for (ItemStack item : guiInventory.getContents()) {
                if (item != null && !item.getType().isAir()) {
                    itemsToSave.add(item.clone());
                }
            }

            // Save the configured items for the player
            plugin.setConfiguredPlayerItems(player.getUniqueId(), itemsToSave);
            player.sendMessage(Component.text("Lista przedmiotów zachowanych po śmierci została zaktualizowana.", NamedTextColor.GREEN));
        }
    }

    public static Component getGuiTitle() {
        return GUI_TITLE;
    }
}
