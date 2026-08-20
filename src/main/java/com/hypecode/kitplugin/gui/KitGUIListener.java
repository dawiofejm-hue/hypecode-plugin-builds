package com.hypecode.kitplugin.gui;

import com.hypecode.kitplugin.KitPlugin;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;

public class KitGUIListener implements Listener {

    private final KitPlugin plugin;

    public KitGUIListener(KitPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        // This is a placeholder for handling GUI clicks.
        // In a real scenario, you would check if the clicked inventory is your kit GUI
        // and then process the click to give a kit to the player.
        if (event.getView().title().equals(plugin.adventure().text("Wybierz Kit"))) { // Check GUI title
            event.setCancelled(true); // Prevent players from taking items from the GUI
            // Implement kit giving logic here based on event.getCurrentItem()
        }
    }
}