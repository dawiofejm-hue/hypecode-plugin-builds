package com.kodari.deathdroploot.utils;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

public class ItemSerialization {

    public static String serialize(ItemStack item) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("item", item);
        return config.saveToString();
    }

    public static ItemStack deserialize(String serializedItem) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(serializedItem);
        } catch (InvalidConfigurationException e) {
            // Re-throw to indicate a problem with deserialization
            throw e;
        }
        return config.getItemStack("item");
    }
}
