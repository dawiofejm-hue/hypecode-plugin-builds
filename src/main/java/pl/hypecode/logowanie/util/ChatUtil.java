package pl.hypecode.logowanie.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.hypecode.logowanie.HypecodeLogowanie;

public class ChatUtil {

    private final HypecodeLogowanie plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public ChatUtil(HypecodeLogowanie plugin) {
        this.plugin = plugin;
    }

    /**
     * Pobiera wiadomość z config.yml i formatuje ją z prefixem. Obsługuje MiniMessage.
     * @param path Ścieżka do wiadomości w config.yml (np. "login_required").
     * @return Sformatowana wiadomość.
     */
    public Component getMessage(String path) {
        String rawMessage = plugin.getMessage(path);
        String prefix = plugin.getMessage("prefix");
        return miniMessage.deserialize(prefix + " " + rawMessage);
    }

    /**
     * Pobiera wiadomość z config.yml, formatuje ją z prefixem i zastępuje placeholder.
     * @param path Ścieżka do wiadomości w config.yml.
     * @param placeholder Placeholder do zastąpienia (np. "%min_password_length%").
     * @param replacement Wartość zastępująca placeholder.
     * @return Sformatowana wiadomość.
     */
    public Component getMessage(String path, String placeholder, String replacement) {
        String rawMessage = plugin.getMessage(path);
        String prefix = plugin.getMessage("prefix");
        return miniMessage.deserialize(prefix + " " + rawMessage.replace(placeholder, replacement));
    }

    /**
     * Wysyła sformatowaną wiadomość do gracza.
     * @param player Gracz, do którego wysłać wiadomość.
     * @param path Ścieżka do wiadomości w config.yml.
     */
    public void sendMessage(Player player, String path) {
        player.sendMessage(getMessage(path));
    }

    /**
     * Wysyła sformatowaną wiadomość do gracza, obsługującą placeholdery.
     * @param player Gracz, do którego wysłać wiadomość.
     * @param path Ścieżka do wiadomości w config.yml.
     * @param placeholder Placeholder do zastąpienia.
     * @param replacement Wartość zastępująca placeholder.
     */
    public void sendMessage(Player player, String path, String placeholder, String replacement) {
        player.sendMessage(getMessage(path, placeholder, replacement));
    }

    /**
     * Wysyła sformatowaną wiadomość do CommandSender (konsola/gracz).
     * @param sender Odbiorca wiadomości.
     * @param path Ścieżka do wiadomości w config.yml.
     */
    public void sendMessage(CommandSender sender, String path) {
        sender.sendMessage(getMessage(path));
    }

    /**
     * Wysyła sformatowaną wiadomość do CommandSender (konsola/gracz), obsługującą placeholdery.
     * @param sender Odbiorca wiadomości.
     * @param path Ścieżka do wiadomości w config.yml.
     * @param placeholder Placeholder do zastąpienia.
     * @param replacement Wartość zastępująca placeholder.
     */
    public void sendMessage(CommandSender sender, String path, String placeholder, String replacement) {
        sender.sendMessage(getMessage(path, placeholder, replacement));
    }
}
