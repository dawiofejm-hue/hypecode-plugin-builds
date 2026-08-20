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
        Objects.requireNonNull(getCommand("dodajitem")).setExecutor(new DodajItemCommand(this));

        getLogger().info("DeathDropLoot has been enabled!");
    }

    @Override
    public void onDisable() {
        // Save current data before plugin disables
        saveConfiguredItems();
        getLogger().info("DeathDropLoot has been disabled!");
    }

    public void loadConfiguredItems() {
        FileConfiguration config = getConfig();
        configuredPlayerItems.clear();
        ConfigurationSection playerItemsSection = config.getConfigurationSection("player-kept-items");
        if (playerItemsSection != null) {
            for (String uuidString : playerItemsSection.getKeys(false)) {
                UUID playerUUID = UUID.fromString(uuidString);
                List<String> serializedItems = playerItemsSection.getStringList(uuidString);
                List<ItemStack> items = new ArrayList<>();
                for (String serializedItem : serializedItems) {
                    try {
                        ItemStack item = ItemSerialization.deserialize(serializedItem);
                        if (item != null) {
                            items.add(item);
                        }
                    } catch (Exception e) {
                        getLogger().warning("Failed to deserialize item for player " + uuidString + ": " + e.getMessage());
                    }
                }
                configuredPlayerItems.put(playerUUID, items);
            }
        }
        getLogger().info("Loaded " + configuredPlayerItems.size() + " player item configurations.");
    }

    public void saveConfiguredItems() {
        FileConfiguration config = getConfig();
        config.set("player-kept-items", null); // Clear existing section to avoid duplicates
        ConfigurationSection playerItemsSection = config.createSection("player-kept-items");
        for (Map.Entry<UUID, List<ItemStack>> entry : configuredPlayerItems.entrySet()) {
            List<String> serializedItems = new ArrayList<>();
            for (ItemStack item : entry.getValue()) {
                if (item != null) {
                    serializedItems.add(ItemSerialization.serialize(item));
                }
            }
            playerItemsSection.set(entry.getKey().toString(), serializedItems);
        }
        saveConfig();
        getLogger().info("Saved " + configuredPlayerItems.size() + " player item configurations.");
    }

    public Map<UUID, List<ItemStack>> getConfiguredPlayerItems() {
        return configuredPlayerItems;
    }

    public void setConfiguredPlayerItems(UUID playerUUID, List<ItemStack> items) {
        if (items == null || items.isEmpty()) {
            configuredPlayerItems.remove(playerUUID);
        } else {
            configuredPlayerItems.put(playerUUID, new ArrayList<>(items)); // Store a copy
        }
        saveConfiguredItems();
    }
}
