package com.kodari.deathdroploot;

import com.kodari.deathdroploot.commands.DodajItemCommand;
import com.kodari.deathdroploot.listeners.DeathListener;
import com.kodari.deathdroploot.listeners.GUIListener;
import com.kodari.deathdroploot.utils.ItemSerialization;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public class DeathDropLootPlugin extends JavaPlugin {

    private final Map<UUID, List<ItemStack>> configuredPlayerItems = new HashMap<>();

    @Override
    public void onEnable() {
        // Load configuration and data
        saveDefaultConfig();
        loadConfiguredItems();

        // Register listeners
        getServer().getPluginManager().registerEvents(new DeathListener(this), this);
        getServer().getPluginManager().registerEvents(new GUIListener(this), this);

        // Register commands
        Objects.requireNonNull(getCommand(