package pl.dawio.hypecodeanarchiacustomitems;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;

public final class MessageManager {
    private final HypecodeAnarchiaCustomItems plugin;
    private FileConfiguration config;

    public MessageManager(HypecodeAnarchiaCustomItems plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        this.config = YamlConfiguration.loadConfiguration(file);
    }

    public String get(String path, String... placeholders) {
        String raw = config.getString("messages." + path);
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String prefix = config.getString("messages.prefix", "");
        String message = prefix + raw;
        for (int i = 0; i < placeholders.length; i += 2) {
            if (i + 1 < placeholders.length) {
                message = message.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
            }
        }
        return ChatColor.translateAlternateColorCodes('&', message);
    }

    public void send(CommandSender sender, String path, String... placeholders) {
        String message = get(path, placeholders);
        if (message != null && !message.isEmpty()) {
            sender.sendMessage(message);
        }
    }
}
