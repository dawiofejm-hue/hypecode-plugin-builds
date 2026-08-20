package io.hypecode.logowanie.manager;

import io.hypecode.logowanie.HypecodeLogowanie;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class LoginManager {

    private final HypecodeLogowanie plugin;
    private final DatabaseManager databaseManager;
    private final Set<UUID> loggedInPlayers = new HashSet<>();
    private final Set<UUID> playersAwaitingAuthentication = new HashSet<>();
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public LoginManager(HypecodeLogowanie plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    /**
     * Sprawdza, czy UUID gracza jest typu premium (wersja 4).
     * @param uuid UUID gracza.
     * @return true jeśli UUID jest typu 4, false w przeciwnym razie.
     */
    public boolean isPremiumPlayer(UUID uuid) {
        // W Paper (tryb online-mode), UUID premium zawsze będą miały wersję 4.
        // W trybie offline, UUID są generowane lokalnie i mogą mieć inne wersje,
        // ale dla graczy premium w proxy (np. Velocity/BungeeCord) powinny być nadal zgodne z Mojangiem.
        return uuid.version() == 4;
    }

    /**
     * Automatycznie loguje gracza premium.
     * Rejestruje konto, jeśli gracz nie był jeszcze w bazie danych.
     * @param player Gracz do zalogowania.
     */
    public void autoLoginPremium(Player player) {
        String playerName = player.getName();
        UUID playerUuid = player.getUniqueId();

        if (!databaseManager.isRegistered(playerName)) {
            // Gracz premium, którego nie ma w bazie - automatyczna rejestracja
            databaseManager.registerPlayer(playerName, playerUuid, "", true); // Puste hasło dla premium
            plugin.getLogger().info("Automatyczna rejestracja gracza premium: " + playerName + " (UUID: " + playerUuid + ").");
        }

        loggedInPlayers.add(playerUuid);
        playersAwaitingAuthentication.remove(playerUuid);
        player.sendMessage(miniMessage.deserialize("<green>Zalogowano automatycznie (premium).</green>"));
        sendLoginTitle(player, true);
        plugin.getLogger().info("Gracz PREMIUM " + playerName + " (UUID: " + playerUuid + ") zostal automatycznie zalogowany.");
    }

    /**
     * Oznacza gracza jako wymagającego uwierzytelnienia.
     * @param player Gracz.
     * @param isRegistered Czy gracz jest już zarejestrowany w bazie.
     */
    public void playerNeedsAuthentication(Player player, boolean isRegistered) {
        playersAwaitingAuthentication.add(player.getUniqueId());
        if (isRegistered) {
            player.sendMessage(miniMessage.deserialize("<yellow>Witaj spowrotem, " + player.getName() + "! Uzyj /login <haslo> aby sie zalogowac.</yellow>"));
        } else {
            player.sendMessage(miniMessage.deserialize("<yellow>Witaj, " + player.getName() + "! Uzyj /register <haslo> <haslo> aby sie zarejestrowac.</yellow>"));
        }
        sendLoginTitle(player, false);
    }

    /**
     * Sprawdza, czy gracz jest zalogowany.
     * @param uuid UUID gracza.
     * @return true jeśli gracz jest zalogowany, false w przeciwnym razie.
     */
    public boolean isLoggedIn(UUID uuid) {
        return loggedInPlayers.contains(uuid);
    }

    /**
     * Usuwa gracza z listy oczekujących na logowanie/zalogowanych po wyjściu z serwera.
     * @param uuid UUID gracza.
     */
    public void removePlayerFromLoginTracking(UUID uuid) {
        loggedInPlayers.remove(uuid);
        playersAwaitingAuthentication.remove(uuid);
    }

    /**
     * Próba rejestracji gracza cracked.
     * @param player Gracz.
     * @param password Hasło do zarejestrowania.
     */
    public void attemptRegister(Player player, String password) {
        String playerName = player.getName();

        if (databaseManager.isRegistered(playerName)) {
            player.sendMessage(miniMessage.deserialize("<red>Jestes juz zarejestrowany! Uzyj /login.</red>"));
            return;
        }

        String hashedPassword = hashPassword(password);
        if (hashedPassword == null) {
            player.sendMessage(miniMessage.deserialize("<red>Wystąpił błąd podczas rejestracji (haszowanie).</red>"));
            return;
        }
        databaseManager.registerPlayer(playerName, player.getUniqueId(), hashedPassword, false);
        loggedInPlayers.add(player.getUniqueId());
        playersAwaitingAuthentication.remove(player.getUniqueId());
        player.sendMessage(miniMessage.deserialize("<green>Pomyslnie zarejestrowano! Zostales automatycznie zalogowany.</green>"));
        plugin.getLogger().info("Gracz CRACKED " + playerName + " (UUID: " + player.getUniqueId() + ") zostal zarejestrowany i zalogowany.");
    }

    /**
     * Próba zalogowania gracza cracked.
     * @param player Gracz.
     * @param password Podane hasło.
     */
    public void attemptLogin(Player player, String password) {
        String playerName = player.getName();

        if (!databaseManager.isRegistered(playerName)) {
            player.sendMessage(miniMessage.deserialize("<red>Nie masz konta! Uzyj /register <haslo> <haslo>.</red>"));
            return;
        }

        String storedHash = databaseManager.getPasswordHash(playerName);
        if (storedHash != null && verifyPassword(password, storedHash)) {
            loggedInPlayers.add(player.getUniqueId());
            playersAwaitingAuthentication.remove(player.getUniqueId());
            player.sendMessage(miniMessage.deserialize("<green>Pomyslnie zalogowano!</green>"));
            plugin.getLogger().info("Gracz CRACKED " + playerName + " (UUID: " + player.getUniqueId() + ") zostal zalogowany.");
        } else {
            player.sendMessage(miniMessage.deserialize("<red>Nieprawidlowe haslo!</red>"));
        }
    }

    /**
     * Haszuje podane hasło przy użyciu SHA-256.
     * @param password Hasło do zaszyfrowania.
     * @return Zaszyfrowane hasło w formie Stringu heksadecymalnego.
     */
    private String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes());
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            plugin.getLogger().severe("Brak algorytmu haszowania SHA-256! " + e.getMessage());
            return null; // Fatalny błąd, powinien zostać obsłużony lepiej w produkcyjnym kodzie
        }
    }

    /**
     * Weryfikuje podane hasło z haszem przechowywanym w bazie.
     * @param password Podane hasło.
     * @param storedHash Hasz hasła z bazy.
     * @return true jeśli hasła się zgadzają, false w przeciwnym razie.
     */
    private boolean verifyPassword(String password, String storedHash) {
        String hashedPassword = hashPassword(password);
        return hashedPassword != null && hashedPassword.equals(storedHash);
    }

    /**
     * Wysyła graczowi title z informacją o statusie logowania.
     * @param player Gracz, do którego ma zostać wysłany title.
     * @param isPremium Czy gracz jest premium.m.
     */
    private void sendLoginTitle(Player player, boolean isPremium) {
        Component titleComponent = miniMessage.deserialize("<dark_purple><bold>LOGOWANIE</bold></dark_purple>");
        Component subtitleComponent;
        if (isPremium) {
            subtitleComponent = miniMessage.deserialize("<white>Zostales zalogowany z konta <green><bold>PREMIUM</bold></green></white>");
        } else {
            subtitleComponent = miniMessage.deserialize("<white>Zostales zalogowany z konta <red><bold>NO-PREMIUM</bold></red></white>");
        }

        Title.Times times = Title.Times.times(Duration.ofMillis(10 * 50), Duration.ofMillis(40 * 50), Duration.ofMillis(10 * 50));
        Title adventureTitle = Title.title(titleComponent, subtitleComponent, times);
        player.showTitle(adventureTitle);
    }
}