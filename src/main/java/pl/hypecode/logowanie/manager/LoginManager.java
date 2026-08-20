package pl.hypecode.logowanie.manager;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitRunnable;
import pl.hypecode.logowanie.HypecodeLogowanie;
import pl.hypecode.logowanie.util.ChatUtil;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class LoginManager implements PluginMessageListener {

    private final HypecodeLogowanie plugin;
    private final DatabaseManager databaseManager;
    private final ChatUtil chatUtil;
    private final Set<UUID> pendingLoginPlayers; // Gracze, którzy muszą się zalogować
    private final ConcurrentHashMap<UUID, BukkitRunnable> loginTimeoutTasks; // Zadania timeoutu logowania
    private final ConcurrentHashMap<UUID, PlayerLoginStatus> playerStatuses; // UUID -> status logowania

    public LoginManager(HypecodeLogowanie plugin, DatabaseManager databaseManager, ChatUtil chatUtil) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        this.chatUtil = chatUtil;
        this.pendingLoginPlayers = new HashSet<>();
        this.loginTimeoutTasks = new ConcurrentHashMap<>();
        this.playerStatuses = new ConcurrentHashMap<>();
    }

    // Enum do przechowywania statusu gracza
    private enum PlayerLoginStatus {
        PREMIUM_LOGGED_IN, // Premium, zalogowany automatycznie
        CRACKED_PENDING_LOGIN, // Cracked, czeka na login/rejestrację
        CRACKED_LOGGED_IN, // Cracked, zalogowany pomyślnie
        UNKNOWN // Status nieznany (np. przed otrzymaniem info z proxy)
    }

    /**
     * Wstępna konfiguracja gracza po dołączeniu do serwera Spigot/Paper.
     * Rola tej metody jest teraz głównie ustawienie trybu gry i wysłanie wstępnych wiadomości,
     * podczas gdy rzeczywista logika premium/cracked jest obsługiwana przez proxy i channel messaging.
     * @param player Gracz, który dołączył.
     */
    public void initialPlayerSetup(Player player) {
        // Ustaw gracza w tryb obserwatora i teleportuj w bezpieczne miejsce tymczasowo
        // (możesz dostosować, np. zamrozić gracza w miejscu)
        player.setGameMode(GameMode.ADVENTURE);
        player.setFlying(false);
        player.setAllowFlight(false);
        player.setHealth(20.0);
        player.setFoodLevel(20);
        // Oczekujemy na informacje od proxy o statusie gracza (premium/cracked)
        // W momencie dołączenia, gracz nie jest jeszcze ani zalogowany, ani premium_logged_in
        playerStatuses.put(player.getUniqueId(), PlayerLoginStatus.UNKNOWN);

        // Zapewnij, że nazwa gracza jest aktualna w bazie danych, jeśli się zmieniła
        databaseManager.updatePlayerName(player.getUniqueId(), player.getName());
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (channel.equals("BungeeCord")) {
            handleBungeeCordMessage(player, message);
        } else if (channel.equals("velocity:playerinfo")) {
            handleVelocityPlayerInfo(player, message);
        }
    }

    private void handleBungeeCordMessage(Player player, byte[] message) {
        ByteArrayDataInput in = ByteStreams.newDataInput(message);
        String subchannel = in.readUTF();

        if (subchannel.equals("LoginStatus")) {
            String statusType = in.readUTF(); // "PREMIUM" or "CRACKED"
            UUID playerUUID = UUID.fromString(in.readUTF());
            String playerName = in.readUTF();

            // Upewnij się, że wiadomość dotyczy faktycznie gracza online na tym serwerze
            // Porównujemy UUID, bo nazwy graczy mogą się różnić (np. zmiana case'a przez proxy)
            if (!player.getUniqueId().equals(playerUUID)) {
                plugin.getLogger().warning("Otrzymano wiadomość LoginStatus dla niewłaściwego gracza: " + playerName + " (UUID: " + playerUUID + "), oczekiwano " + player.getName() + " (UUID: " + player.getUniqueId() + ").");
                return;
            }

            plugin.getLogger().info("Otrzymano LoginStatus dla gracza " + playerName + ": " + statusType);

            if (statusType.equals("PREMIUM")) {
                handlePremiumPlayer(player, playerUUID, playerName);
            } else if (statusType.equals("CRACKED")) {
                handleCrackedPlayer(player, playerUUID, playerName);
            } else {
                plugin.getLogger().warning("Nieznany status logowania: " + statusType + " dla gracza: " + playerName);
            }
        } else {
            plugin.getLogger().fine("Otrzymano nieobsługiwany subkanał BungeeCord: " + subchannel + " od " + player.getName());
        }
    }

    private void handleVelocityPlayerInfo(Player player, byte[] message) {
        ByteArrayDataInput in = ByteStreams.newDataInput(message);
        String subchannel = in.readUTF();

        if (subchannel.equals("PlayerInfo")) {
            UUID uuid = UUID.fromString(in.readUTF());
            String username = in.readUTF();
            boolean isOnline = in.readBoolean();
            // Jeśli potrzebujesz, możesz tutaj przechowywać status online
            // lub po prostu zignorować, ponieważ 'LoginStatus' od Bungee/Velocity jest ważniejszy
            // w kontekście tego pluginu.
            plugin.getLogger().fine("Otrzymano PlayerInfo dla " + username + " (online: " + isOnline + ").");
        }
    }

    /**
     * Obsługuje gracza premium: automatyczne logowanie/rejestracja.
     * @param player Gracz premium.
     * @param uuid UUID gracza.
     * @param playerName Nazwa gracza.
     */
    private void handlePremiumPlayer(Player player, UUID uuid, String playerName) {
        // 1. Sprawdź, czy istnieje cracked gracz z takim samym nickiem.
        UUID crackedUUIDForName = databaseManager.getUUIDByPlayerName(playerName);

        if (crackedUUIDForName != null && !crackedUUIDForName.equals(uuid)) {
            // Istnieje ZAREJESTROWANY cracked gracz z tym nickiem, premium ma pierwszeństwo.
            plugin.getLogger().info("Gracz premium " + playerName + "(" + uuid + ") przejmuje nick od gracza cracked (" + crackedUUIDForName + ").");

            Player crackedPlayerOnline = plugin.getServer().getPlayer(crackedUUIDForName);
            if (crackedPlayerOnline != null) {
                // Jeśli gracz cracked jest online, wyrzuć go.
                crackedPlayerOnline.kick(chatUtil.getMessage(player, "kicked_by_premium_player"));
                plugin.getLogger().info("Wyrzucono gracza cracked " + crackedPlayerOnline.getName() + " z powodu przejęcia nicku przez premium.");
            }
            // Usuń dane starego gracza cracked, aby zapobiec konfliktom i zwolnić nick.
            // W tej implementacji usuwamy cały wpis, ponieważ to premium jest autoryzowane.
            databaseManager.deletePlayer(crackedUUIDForName);
        }
        
        // 2. Upewnij się, że nick gracza premium jest prawidłowo zapisany w bazie danych pod jego UUID.
        // Ten krok jest kluczowy, aby `getUUIDByPlayerName` zawsze zwracał prawidłowe UUID premium.
        databaseManager.updatePlayerName(uuid, playerName);

        // 3. Automatyczna rejestracja, jeśli nie zarejestrowano
        if (!databaseManager.isRegistered(uuid)) {
            // Generujemy unikalne hasło dla konta premium (nie będzie używane do logowania, ale jest wymagane w bazie)
            String dummyPassword = generateDummyPassword();
            String hashedPassword = hashPassword(dummyPassword);
            databaseManager.registerPlayer(uuid, playerName, hashedPassword);
            player.sendMessage(chatUtil.getMessage(player, "premium_auto_registered"));
            plugin.getLogger().info("Automatycznie zarejestrowano konto premium dla gracza: " + playerName + " (" + uuid + ").");
        }

        // 4. Automatyczne logowanie
        player.sendMessage(chatUtil.getMessage(player, "premium_auto_logged_in"));
        sendLoginTitle(player, "PREMIUM");
        completeLogin(player);
        playerStatuses.put(uuid, PlayerLoginStatus.PREMIUM_LOGGED_IN);
    }

    /**
     * Obsługuje gracza cracked: wymaga rejestracji/logowania.
     * @param player Gracz cracked.
     * @param uuid UUID gracza.
     * @param playerName Nazwa gracza.
     */
    private void handleCrackedPlayer(Player player, UUID uuid, String playerName) {
        // Sprawdź, czy nick gracza cracked nie jest już zajęty przez gracza premium.
        // To powinno być już obsłużone na poziomie proxy/backendu, ale jako dodatkowe zabezpieczenie.
        // Jeśli premium gracz używa tego nicku, ten cracked gracz powinien zostać wyrzucony.
        UUID premiumUUIDForName = databaseManager.getUUIDByPlayerName(playerName);
        if (premiumUUIDForName != null && databaseManager.isRegistered(premiumUUIDForName) && !premiumUUIDForName.equals(uuid)) {
            // Istnieje zarejestrowany gracz (premium lub cracked) z tym nickiem, ale ma inne UUID.
            // Jeśli ten gracz z innym UUID jest premium, to ten cracked gracz powinien zostać wyrzucony.
            // Logika powinna już być w handlePremiumPlayer, ale tutaj jako double-check.
            player.kick(chatUtil.getMessage(player, "kicked_by_premium_player"));
            plugin.getLogger().warning("Gracz cracked " + playerName + " próbował dołączyć, ale nick jest zajęty przez innego gracza (prawdopodobnie premium). Wyrzucono.");
            return;
        }

        // Aktualizuj nazwę gracza w bazie danych na wypadek zmiany case'a lub innych modyfikacji
        databaseManager.updatePlayerName(uuid, playerName);

        pendingLoginPlayers.add(uuid);
        playerStatuses.put(uuid, PlayerLoginStatus.CRACKED_PENDING_LOGIN); // Oznacz jako niezalogoWany

        startLoginTimeout(player);

        // Sprawdzamy, czy gracz jest już zarejestrowany
        if (databaseManager.isRegistered(uuid)) {
            player.sendMessage(chatUtil.getMessage(player, "cracked_login_prompt"));
        } else {
            player.sendMessage(chatUtil.getMessage(player, "cracked_register_prompt"));
        }
        player.sendMessage(chatUtil.getMessage(player, "cracked_movement_restriction"));
        sendLoginTitle(player, "NO-PREMIUM");
    }

    /**
     * Rozpoczyna odliczanie czasu na logowanie dla gracza.
     * @param player Gracz.
     */
    private void startLoginTimeout(Player player) {
        UUID uuid = player.getUniqueId();
        // Anuluj poprzednie zadanie timeoutu, jeśli istnieje
        BukkitRunnable existingTask = loginTimeoutTasks.remove(uuid);
        if (existingTask != null) {
            existingTask.cancel();
        }

        long loginTimeoutSeconds = plugin.getSettingInt("login_timeout_seconds");

        BukkitRunnable task = new BukkitRunnable() {
            @Override
            public void run() {
                if (pendingLoginPlayers.contains(uuid)) {
                    player.sendMessage(chatUtil.getMessage(player, "login_timeout_kick"));
                    player.kick(chatUtil.getMessage(player, "login_timeout_kick_message"));
                    removePendingLogin(uuid);
                }
            }
        };
        task.runTaskLater(plugin, loginTimeoutSeconds * 20L); // 20 ticków = 1 sekunda
        loginTimeoutTasks.put(uuid, task);
    }

    /**
     * Anuluje zadanie timeoutu logowania dla gracza.
     * @param uuid UUID gracza.
     */
    private void cancelLoginTimeout(UUID uuid) {
        BukkitRunnable task = loginTimeoutTasks.remove(uuid);
        if (task != null) {
            task.cancel();
        }
    }

    /**
     * Sprawdza, czy gracz oczekuje na zalogowanie/rejestrację.
     * @param uuid UUID gracza.
     * @return true, jeśli gracz oczekuje, w przeciwnym razie false.
     */
    public boolean isPendingLogin(UUID uuid) {
        return playerStatuses.getOrDefault(uuid, PlayerLoginStatus.UNKNOWN) == PlayerLoginStatus.CRACKED_PENDING_LOGIN;
    }

    /**
     * Usuwa gracza z listy oczekujących na logowanie.
     * @param uuid UUID gracza.
     */
    public void removePendingLogin(UUID uuid) {
        pendingLoginPlayers.remove(uuid);
        cancelLoginTimeout(uuid);
        // Jeśli gracz nie zalogował się, ale opuścił serwer, usuń go z mapy statusów, ale nie oznaczaj jako zalogowanego
        if (playerStatuses.get(uuid) == PlayerLoginStatus.CRACKED_PENDING_LOGIN) {
             playerStatuses.remove(uuid); // Usunięcie statusu (wróci do UNKNOWN lub ustawi się na nowo przy ponownym połączeniu)
        }
    }

    /**
     * Sprawdza, czy gracz jest oznaczony jako premium (UUID v4) i został zalogowany automatycznie.
     * @param uuid UUID gracza.
     * @return true, jeśli gracz jest premium i zalogowany, w przeciwnym razie false.
     */
    public boolean isPremium(UUID uuid) {
        return playerStatuses.getOrDefault(uuid, PlayerLoginStatus.UNKNOWN) == PlayerLoginStatus.PREMIUM_LOGGED_IN;
    }

    /**
     * Próbuje zalogować gracza.
     * @param player Gracz.
     * @param password Podane hasło.
     */
    public void attemptLogin(Player player, String password) {
        UUID uuid = player.getUniqueId();

        if (!isPendingLogin(uuid)) {
            player.sendMessage(chatUtil.getMessage(player, "not_pending_login"));
            return;
        }

        if (!databaseManager.isRegistered(uuid)) {
            player.sendMessage(chatUtil.getMessage(player, "not_registered"));
            return;
        }

        String hashedPassword = hashPassword(password);
        if (hashedPassword.equals(databaseManager.getHashedPassword(uuid))) {
            player.sendMessage(chatUtil.getMessage(player, "login_success"));
            sendLoginTitle(player, "NO-PREMIUM");
            completeLogin(player);
            playerStatuses.put(uuid, PlayerLoginStatus.CRACKED_LOGGED_IN);
        } else {
            player.sendMessage(chatUtil.getMessage(player, "invalid_password"));
        }
    }

    /**
     * Próbuje zarejestrować gracza.
     * @param player Gracz.
     * @param password Podane hasło.
     * @param confirmPassword Potwierdzenie hasła.
     */
    public void attemptRegister(Player player, String password, String confirmPassword) {
        UUID uuid = player.getUniqueId();

        if (!isPendingLogin(uuid)) {
            player.sendMessage(chatUtil.getMessage(player, "not_pending_login"));
            return;
        }

        if (databaseManager.isRegistered(uuid)) {
            player.sendMessage(chatUtil.getMessage(player, "already_registered"));
            return;
        }

        int minPasswordLength = plugin.getSettingInt("min_password_length");
        if (password.length() < minPasswordLength) {
            player.sendMessage(chatUtil.getMessage(player, "password_too_short", "%min_password_length%", String.valueOf(minPasswordLength)));
            return;
        }

        if (!password.equals(confirmPassword)) {
            player.sendMessage(chatUtil.getMessage(player, "passwords_do_not_match"));
            return;
        }

        String hashedPassword = hashPassword(password);
        databaseManager.registerPlayer(uuid, player.getName(), hashedPassword);
        player.sendMessage(chatUtil.getMessage(player, "register_success"));
        sendLoginTitle(player, "NO-PREMIUM");
        completeLogin(player);
        playerStatuses.put(uuid, PlayerLoginStatus.CRACKED_LOGGED_IN);
    }

    /**
     * Kończy proces logowania/rejestracji, przywraca gracza do normalnego stanu.
     * @param player Gracz.
     */
    private void completeLogin(Player player) {
        UUID uuid = player.getUniqueId();
        cancelLoginTimeout(uuid); // Zawsze anuluj timeout, nawet jeśli gracz był premium
        pendingLoginPlayers.remove(uuid); // Upewnij się, że nie ma go na liście pending

        // Wysyłamy informację do proxy, że gracz został zalogowany
        // To pozwoli proxy na przekierowanie gracza na właściwy serwer lub odblokowanie jego ruchu
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeUTF("PlayerLoggedIn");
        out.writeUTF(uuid.toString());
        player.sendPluginMessage(plugin, "BungeeCord", out.toByteArray());

        // Przywróć tryb gry, np. na SURVIVAL, jeśli chcesz
        player.setGameMode(plugin.getDefaultGameModeAfterLogin());

        // Opcjonalnie teleportuj gracza do jego spawnu
        if (plugin.getSettingBoolean("teleport_to_spawn_on_login")) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                Location spawnLoc = plugin.getServer().getWorlds().get(0).getSpawnLocation();
                player.teleport(spawnLoc);
            }, 1L); // Małe opóźnienie, aby uniknąć problemów z ładowaniem chunka
        }

        // Inne ustawienia, np. usunięcie efektów wizualnych
    }

    /**
     * Haszuje podane hasło przy użyciu SHA-256.
     * @param password Hasło do zaszyfrowania.
     * @return Zaszyfrowane hasło w formacie Base64.
     */
    private String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            plugin.getLogger().log(Level.SEVERE, "Błąd podczas haszowania hasła: " + e.getMessage());
            // W przypadku błędu, zwróć puste hasło lub rzuć wyjątek, w zależności od polityki bezpieczeństwa
            return "";
        }
    }

    /**
     * Generuje "fikcyjne" hasło dla graczy premium (nie jest używane do logowania).
     * @return Fikcyjne hasło.
     */
    private String generateDummyPassword() {
        return UUID.randomUUID().toString();
    }

    /**
     * Wysyła title do gracza. Używa Adventure Components.
     * @param player Gracz, do którego ma zostać wysłany title.
     * @param loginType Typ logowania ('PREMIUM' lub 'NO-PREMIUM').
     */
    private void sendLoginTitle(Player player, String loginType) {
        TextColor headerColor = TextColor.fromHexString(plugin.getSettingString("title_header_color"));
        long fadeIn = plugin.getSettingInt("title_fade_in_ms");
        long stay = plugin.getSettingInt("title_stay_ms");
        long fadeOut = plugin.getSettingInt("title_fade_out_ms");

        Component titleComponent = Component.text("LOGOWANIE", headerColor);
        Component subtitleComponent;

        if ("PREMIUM".equals(loginType)) {
            subtitleComponent = Component.text("Zostałeś zalogowany z konta ", NamedTextColor.WHITE).append(Component.text("PREMIUM", NamedTextColor.GREEN));
        } else {
            subtitleComponent = Component.text("Zostałeś zalogowany z konta ", NamedTextColor.WHITE).append(Component.text("NO-PREMIUM", NamedTextColor.RED));
        }

        Title.Times times = Title.Times.times(Duration.ofMillis(fadeIn), Duration.ofMillis(stay), Duration.ofMillis(fadeOut));
        Title fullTitle = Title.title(titleComponent, subtitleComponent, times);
        player.showTitle(fullTitle);
    }
}
