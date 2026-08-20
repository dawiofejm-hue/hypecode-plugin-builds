package com.kodari.deathdroploot;

import org.bukkit.plugin.java.JavaPlugin;

public class DeathDropLootPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        // Register the death listener
        getServer().getPluginManager().registerEvents(new DeathListener(this), this);
        getLogger().info("DeathDropLoot has been enabled!");
    }

    @Override
    public void onDisable() {
        getLogger().info("DeathDropLoot has been disabled!");
    }
}
