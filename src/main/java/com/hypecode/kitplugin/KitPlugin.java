package com.hypecode.kitplugin;

import com.hypecode.kitplugin.command.KitCommand;
import com.hypecode.kitplugin.gui.KitGUIListener;
import com.hypecode.kitplugin.manager.KitManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

public final class KitPlugin extends JavaPlugin {

    private KitManager kitManager;

    @Override
    public void onEnable() {
        // Load configuration and kits
        saveDefaultConfig();
        this.kitManager = new KitManager(this);
        kitManager.loadKits();

        // Register command
        Objects.requireNonNull(getCommand("kit")).setExecutor(new KitCommand(this));

        // Register event listeners
        getServer().getPluginManager().registerEvents(new KitGUIListener(this), this);

        getLogger().info("KitPlugin has been enabled!");
    }

    @Override
    public void onDisable() {
        // Save kits (if any changes were made, though current implementation only loads)
        kitManager.saveKits(); // Good practice even if currently not modifying through commands
        getLogger().info("KitPlugin has been disabled!");
    }

    public KitManager getKitManager() {
        return kitManager;
    }
}
