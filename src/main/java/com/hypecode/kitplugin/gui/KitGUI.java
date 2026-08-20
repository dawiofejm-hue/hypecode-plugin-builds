package com.hypecode.kitplugin.gui;

import com.hypecode.kitplugin.KitPlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

public class KitGUI {

    private final KitPlugin plugin;

    public KitGUI(KitPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        // This is a placeholder for the actual GUI creation logic.
        // In a real scenario, this would dynamically create an Inventory
        // populated with kit items based on data from KitManager.
        Inventory gui = Bukkit.createInventory(null, 9, Component.text("Wybierz Kit"));

        // Example: Add a placeholder item
        // gui.setItem(0, new ItemStack(Material.DIAMOND_SWORD, 1));

        player.openInventory(gui);
    }
}