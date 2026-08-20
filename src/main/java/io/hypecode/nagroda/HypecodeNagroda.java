package io.hypecode.nagroda;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import javax.security.auth.login.LoginException;
import java.awt.Color;
import java.util.EnumSet;
import java.util.Objects;
import java.util.logging.Level;

public class HypecodeNagroda extends JavaPlugin {

    private JDA jda;
    private FileConfiguration config;
    private MiniMessage miniMessage;

    @Override
    public void onEnable() {
        miniMessage = MiniMessage.miniMessage();
        // Zapisz domyślny config.yml, jeśli jeszcze nie istnieje
        saveDefaultConfig();
        // Załaduj konfigurację
        loadPluginConfig();

        // Inicjalizacja Discorda, jeśli włączony
        if (config.getBoolean("discord-enabled", false)) {
            String botToken = config.getString("bot-token");
            if (botToken == null || botToken.isEmpty() || botToken.equals("TWÓJ_TOKEN_BOTA_DISCORD")) {
                getLogger().warning("Discord jest włączony, ale 'bot-token' nie został poprawnie ustawiony w config.yml! Integracja z Discordem będzie wyłączona.");
                return;
            }

            try {
                jda = JDABuilder.createDefault(botToken, EnumSet.noneOf(GatewayIntent.class))
                        .setAutoReconnect(true)
                        .setBulkDeleteSplittingEnabled(false)
                        .build();
                jda.awaitReady(); // Czekaj, aż bot się zaloguje
                getLogger().info("Pomyślnie połączono z Discordem!");
                sendStartupEmbed();
            } catch (LoginException e) {
                getLogger().log(Level.SEVERE, "Błąd logowania bota Discord! Sprawdź token bota. " + e.getMessage());
                jda = null;
            } catch (InterruptedException e) {
                getLogger().log(Level.SEVERE, "Przerwano łączenie z Discordem. " + e.getMessage());
                Thread.currentThread().interrupt(); // Przywróć status przerwania
                jda = null;
            } catch (Exception e) {
                getLogger().log(Level.SEVERE, "Wystąpił nieoczekiwany błąd podczas łączenia z Discordem: " + e.getMessage());
                jda = null;
            }
        } else {
            getLogger().info("Integracja z Discordem jest wyłączona w config.yml.");
        }

        // Rejestracja komendy
        Objects.requireNonNull(getCommand("discordnagroda")).setExecutor(this);
        getLogger().info("Plugin HypecodeNagroda został włączony!");
    }

    @Override
    public void onDisable() {
        if (jda != null) {
            getLogger().info("Zamykanie połączenia z Discordem...");
            jda.shutdown();
        }
        getLogger().info("Plugin HypecodeNagroda został wyłączony.");
    }

    private void loadPluginConfig() {
        reloadConfig(); // Przeładowuje config z dysku
        config = getConfig(); // Pobiera zaktualizowany config
    }

    private void sendStartupEmbed() {
        if (jda == null) return;

        String channelId = config.getString("channel-id");
        if (channelId == null || channelId.isEmpty() || channelId.equals("ID_KANAŁU_DISCORD")) {
            getLogger().warning("'channel-id' nie zostało poprawnie ustawione w config.yml. Nie mogę wysłać embeda startowego.");
            return;
        }

        TextChannel channel = jda.getTextChannelById(channelId);
        if (channel == null) {
            getLogger().warning("Nie znaleziono kanału Discord o ID: " + channelId + ". Sprawdź, czy bot ma do niego dostęp i ID jest poprawne.");
            return;
        }

        EmbedBuilder embedBuilder = new EmbedBuilder();

        embedBuilder.setTitle(config.getString("embed-title", "Plugin Hypecode Nagroda został uruchomiony!"));
        embedBuilder.setDescription(config.getString("embed-description", "Serwer zintegrowany z Discordem czeka na graczy!"));
        embedBuilder.setColor(new Color(config.getInt("embed-color-decimal", 65280))); // Domyślnie zielony
        embedBuilder.setAuthor(config.getString("plugin-name-display", "Hypecode Nagroda Discord"));

        String thumbnailUrl = config.getString("embed-thumbnail-url");
        if (thumbnailUrl != null && !thumbnailUrl.isEmpty()) {
            embedBuilder.setThumbnail(thumbnailUrl);
        }

        String footerIconUrl = config.getString("embed-footer-icon-url");
        String footerText = config.getString("embed-footer-text", "Zasilane przez Hypecode Nagroda | Dawio");
        if (footerIconUrl != null && !footerIconUrl.isEmpty()) {
            embedBuilder.setFooter(footerText, footerIconUrl);
        } else {
            embedBuilder.setFooter(footerText);
        }

        channel.sendMessageEmbeds(embedBuilder.build()).queue(success -> {
            getLogger().info("Pomyślnie wysłano embed startowy na kanał Discord: " + channel.getName());
        }, failure -> {
            getLogger().log(Level.WARNING, "Nie udało się wysłać embeda startowego na kanał Discord: " + failure.getMessage());
        });
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("discordnagroda")) {
            return false;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("hypecode.nagroda.admin")) {
                sender.sendMessage(miniMessage.deserialize(config.getString("no-permission", "<red>Nie masz uprawnień do użycia tej komendy.")));
                return true;
            }
            try {
                loadPluginConfig();
                sender.sendMessage(miniMessage.deserialize(config.getString("reload-success", "<green>Konfiguracja pluginu Hypecode Nagroda została przeładowana!")));
                getLogger().info("Plugin HypecodeNagroda został przeładowany.");
            } catch (Exception e) {
                sender.sendMessage(miniMessage.deserialize(config.getString("reload-fail", "<red>Błąd podczas przeładowywania konfiguracji pluginu! Sprawdź konsolę.")));
                getLogger().log(Level.SEVERE, "Błąd podczas przeładowywania konfiguracji pluginu!", e);
            }
            return true;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage(miniMessage.deserialize(config.getString("player-only", "<red>Tylko gracze mogą używać tej komendy.")));
            return true;
        }

        Player player = (Player) sender;

        if (!config.getBoolean("discord-enabled", false) || jda == null) {
            player.sendMessage(miniMessage.deserialize(config.getString("discord-disabled-message", "<red>Integracja z Discordem jest wyłączona lub niepoprawnie skonfigurowana.")));
            return true;
        }

        // Pobierz komendę do wykonania
        String rewardCommand = config.getString("reward-command");
        if (rewardCommand == null || rewardCommand.isEmpty()) {
            player.sendMessage(miniMessage.deserialize(config.getString("reward-error-message", "<red>Nie udało się odebrać nagrody. Skontaktuj się z administracją serwera.")));
            getLogger().warning("Brak 'reward-command' w config.yml! Nie mogę nadać nagrody.");
            return true;
        }

        // Zastąp placeholder nazwy gracza
        String finalCommand = rewardCommand.replace("{PLAYER_NAME}", player.getName());

        // Wykonaj komendę przez konsolę
        getServer().dispatchCommand(getServer().getConsoleSender(), finalCommand);

        // Wyślij wiadomość do gracza
        player.sendMessage(miniMessage.deserialize(config.getString("reward-success-message", "<green>Pomyślnie odebrano nagrodę z Discorda! Sprawdź swój ekwipunek.")));

        getLogger().info("Gracz " + player.getName() + " odebrał nagrodę Discord. Wykonano komendę: " + finalCommand);
        return true;
    }
}
