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
        // Save data before disabling
        saveConfiguredItems();
        getLogger().info("DeathDropLoot has been disabled!");
    }

    public Map<UUID, List<ItemStack>> getConfiguredPlayerItems() {
        return configuredPlayerItems;
    }

    private void loadConfiguredItems() {
        FileConfiguration config = getConfig();
        if (config.isConfigurationSection("player-items")) {
            ConfigurationSection playerItemsSection = config.getConfigurationSection("player-items");
            if (playerItemsSection != null) {
                for (String uuidStr : playerItemsSection.getKeys(false)) {
                    try {
                        UUID playerUuid = UUID.fromString(uuidStr);
                        List<String> serializedItems = playerItemsSection.getStringList(uuidStr);
                        List<ItemStack> items = new ArrayList<>();
                        for (String serializedItem : serializedItems) {
                            items.add(ItemSerialization.deserialize(serializedItem));
                        }
                        configuredPlayerItems.put(playerUuid, items);
                    } catch (IllegalArgumentException e) {
                        getLogger().warning("Invalid UUID found in config: " + uuidStr);
                    } catch (Exception e) {
                        getLogger().warning("Could not deserialize item for player " + uuidStr + ": " + e.getMessage());
                    }
                }
            }
        }
        getLogger().info("Loaded " + configuredPlayerItems.size() + " player item configurations.");
    }

    public void saveConfiguredItems() {
        FileConfiguration config = getConfig();
        config.set("player-items", null); // Clear existing section
        ConfigurationSection playerItemsSection = config.createSection("player-items");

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
}
