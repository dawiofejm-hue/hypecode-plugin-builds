package pl.hypecode.logowanie.manager;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import pl.hypecode.logowanie.HypecodeLogowanie;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LoginManager {

    private final HypecodeLogowanie plugin;
    private final DatabaseManager databaseManager;
    private final Set<UUID> pendingLoginPlayers; // Gracze, którzy muszą się zalogować
    private final ConcurrentHashMap<UUID, BukkitRunnable> loginTimeoutTasks; // Zadania timeoutu logowania
    private final ConcurrentHashMap<UUID, Boolean> loggedInPlayers; // Gracze zalogowani (true) / premium (true)

    private final long loginTimeoutSeconds = 30; // Czas na zalogowanie w sekundach

    public LoginManager(HypecodeLogowanie plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        this.pendingLoginPlayers = new HashSet<>();
        this.loginTimeoutTasks = new ConcurrentHashMap<>();
        this.loggedInPlayers = new ConcurrentHashMap<>();
    }

    /**
     * Obsługuje dołączanie gracza do serwera.
     * Rozróżnia graczy premium od cracked i inicjuje proces logowania.
     * @param player Gracz, który dołączył.
     */
    public void handlePlayerJoin(Player player) {
        UUID playerUUID = player.getUniqueId();
        String playerName = player.getName();

        // Ustaw gracza w tryb obserwatora i teleportuj w bezpieczne miejsce tymczasowo
        // (możesz dostosować, np. zamrozić gracza w miejscu)
        player.setGameMode(GameMode.ADVENTURE);
        player.setFlying(false);
        player.setAllowFlight(false);
        player.setHealth(20.0);
        player.setFoodLevel(20);

        // Sprawdź, czy UUID jest premium (wersja 4) czy cracked (wersja 3)
        boolean isPlayerPremium = playerUUID.version() == 4;

        if (isPlayerPremium) {
            // Gracz premium
            player.sendMessage(Component.text("Wykryto konto premium.", NamedTextColor.GREEN));
            handlePremiumPlayer(player, playerUUID, playerName);
        } else {
            // Gracz cracked (no-premium)
            player.sendMessage(Component.text("Wykryto konto no-premium.", NamedTextColor.YELLOW));
            handleCrackedPlayer(player, playerUUID, playerName);
        }
    }

    /**
     * Obsługuje gracza premium: automatyczne logowanie/rejestracja.
     * @param player Gracz premium.
     * @param uuid UUID gracza.
     * @param playerName Nazwa gracza.
     */
    private void handlePremiumPlayer(Player player, UUID uuid, String playerName) {
        // Ochrona przed przejęciem nicku: sprawdź, czy istnieje cracked gracz z takim samym nickiem.
        UUID crackedUUIDForName = databaseManager.getUUIDByPlayerName(playerName);

        if (crackedUUIDForName != null && !crackedUUIDForName.equals(uuid)) {
            // Istnieje cracked gracz z takim nickiem, premium ma pierwszeństwo.
            plugin.getLogger().info("Gracz premium " + playerName + "(" + uuid + ") przejmuje nick od gracza cracked (" + crackedUUIDForName + ").");
            // Jeśli cracked gracz był zarejestrowany, jego dane zostają powiązane z nowym UUID premium.
            // W tej implementacji, po prostu aktualizujemy mapowanie nicku na UUID premium.
            databaseManager.updatePlayerNameMapping(uuid, playerName, crackedUUIDForName);
        }

        // Automatyczna rejestracja, jeśli nie zarejestrowano
        if (!databaseManager.isRegistered(uuid)) {
            // Generujemy unikalne hasło dla konta premium (nie będzie używane, ale jest w bazie)
            String dummyPassword = generateDummyPassword();
            String hashedPassword = hashPassword(dummyPassword);
            databaseManager.registerPlayer(uuid, playerName, hashedPassword);
            player.sendMessage(Component.text("Twoje konto premium zostało automatycznie zarejestrowane.", NamedTextColor.GREEN));
            plugin.getLogger().info("Automatycznie zarejestrowano konto premium dla gracza: " + playerName + " (" + uuid + ").");
        }

        // Automatyczne logowanie
        player.sendMessage(Component.text("Zalogowano automatycznie (premium).", NamedTextColor.GREEN));
        sendTitle(player, 
                Component.text("LOGOWANIE", TextColor.fromHexString("#D4AF37")),
                Component.text("Zostałeś zalogowany z konta ", NamedTextColor.WHITE).append(Component.text("PREMIUM", NamedTextColor.GREEN)));
        completeLogin(player);
        loggedInPlayers.put(uuid, true);
    }

    /**
     * Obsługuje gracza cracked: wymaga rejestracji/logowania.
     * @param player Gracz cracked.
     * @param uuid UUID gracza.
     * @param playerName Nazwa gracza.
     */
    private void handleCrackedPlayer(Player player, UUID uuid, String playerName) {
        pendingLoginPlayers.add(uuid);
        loggedInPlayers.put(uuid, false); // Oznacz jako niezalogoWany

        startLoginTimeout(player);

        // Sprawdzamy, czy gracz jest już zarejestrowany
        if (databaseManager.isRegistered(uuid)) {
            player.sendMessage(Component.text("Witaj! Jesteś graczem no-premium. Użyj ", NamedTextColor.YELLOW)
                    .append(Component.text("/login <haslo> ", NamedTextColor.GREEN))
                    .append(Component.text("żeby się zalogować.", NamedTextColor.YELLOW)));
            player.sendMessage(Component.text("Nie możesz się poruszać ani używać komend do momentu zalogowania.", NamedTextColor.RED));
        } else {
            player.sendMessage(Component.text("Witaj! Jesteś graczem no-premium. Użyj ", NamedTextColor.YELLOW)
                    .append(Component.text("/register <haslo> <powtorz_haslo> ", NamedTextColor.GREEN))
                    .append(Component.text("żeby się zarejestrować.", NamedTextColor.YELLOW)));
            player.sendMessage(Component.text("Nie możesz się poruszać ani używać komend do momentu zarejestrowania.", NamedTextColor.RED));
        }
        sendTitle(player, 
                Component.text("LOGOWANIE", TextColor.fromHexString("#D4AF37")),
                Component.text("Zostałeś zalogowany z konta ", NamedTextColor.WHITE).append(Component.text("NO-PREMIUM", NamedTextColor.RED)));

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

        BukkitRunnable task = new BukkitRunnable() {
            @Override
            public void run() {
                if (pendingLoginPlayers.contains(uuid)) {
                    player.sendMessage(Component.text("Czas na logowanie minął! Zostałeś wyrzucony z serwera.", NamedTextColor.RED));
                    player.kick(Component.text("Czas na logowanie minął! Spróbuj ponownie.", NamedTextColor.RED));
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
        return pendingLoginPlayers.contains(uuid);
    }

    /**
     * Usuwa gracza z listy oczekujących na logowanie.
     * @param uuid UUID gracza.
     */
    public void removePendingLogin(UUID uuid) {
        pendingLoginPlayers.remove(uuid);
        cancelLoginTimeout(uuid);
    }

    /**
     * Sprawdza, czy gracz jest oznaczony jako premium (UUID v4) i został zalogowany automatycznie.
     * @param uuid UUID gracza.
     * @return true, jeśli gracz jest premium i zalogowany, w przeciwnym razie false.
     */
    public boolean isPremium(UUID uuid) {
        return loggedInPlayers.containsKey(uuid) && loggedInPlayers.get(uuid) && uuid.version() == 4;
    }

    /**
     * Próbuje zalogować gracza.
     * @param player Gracz.
     * @param password Podane hasło.
     */
    public void attemptLogin(Player player, String password) {
        UUID uuid = player.getUniqueId();

        if (!isPendingLogin(uuid)) {
            player.sendMessage(Component.text("Nie musisz się logować.", NamedTextColor.RED));
            return;
        }

        if (!databaseManager.isRegistered(uuid)) {
            player.sendMessage(Component.text("Nie jesteś zarejestrowany. Użyj /register <haslo> <powtorz_haslo>.", NamedTextColor.RED));
            return;
        }

        String hashedPassword = hashPassword(password);
        if (hashedPassword.equals(databaseManager.getHashedPassword(uuid))) {
            player.sendMessage(Component.text("Pomyślnie zalogowano!", NamedTextColor.GREEN));
            sendTitle(player,
                    Component.text("LOGOWANIE", TextColor.fromHexString("#D4AF37")),
                    Component.text("Zostałeś zalogowany z konta ", NamedTextColor.WHITE).append(Component.text("NO-PREMIUM", NamedTextColor.GREEN)));
            completeLogin(player);
        } else {
            player.sendMessage(Component.text("Nieprawidłowe hasło. Spróbuj ponownie.", NamedTextColor.RED));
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
            player.sendMessage(Component.text("Nie musisz się rejestrować.", NamedTextColor.RED));
            return;
        }

        if (databaseManager.isRegistered(uuid)) {
            player.sendMessage(Component.text("Jesteś już zarejestrowany. Użyj /login <haslo>.", NamedTextColor.RED));
            return;
        }

        if (password.length() < 6) {
            player.sendMessage(Component.text("Hasło musi mieć co najmniej 6 znaków.", NamedTextColor.RED));
            return;
        }

        if (!password.equals(confirmPassword)) {
            player.sendMessage(Component.text("Hasła nie pasują do siebie. Spróbuj ponownie.", NamedTextColor.RED));
            return;
        }

        String hashedPassword = hashPassword(password);
        databaseManager.registerPlayer(uuid, player.getName(), hashedPassword);
        player.sendMessage(Component.text("Pomyślnie zarejestrowano! Zostałeś automatycznie zalogowany.", NamedTextColor.GREEN));
        sendTitle(player,
                    Component.text("LOGOWANIE", TextColor.fromHexString("#D4AF37")),
                    Component.text("Zostałeś zalogowany z konta ", NamedTextColor.WHITE).append(Component.text("NO-PREMIUM", NamedTextColor.GREEN)));
        completeLogin(player);
    }

    /**
     * Kończy proces logowania/rejestracji, przywraca gracza do normalnego stanu.
     * @param player Gracz.
     */
    private void completeLogin(Player player) {
        UUID uuid = player.getUniqueId();
        removePendingLogin(uuid);
        loggedInPlayers.put(uuid, true);

        // Przywróć tryb gry, np. na SURVIVAL, jeśli chcesz
        player.setGameMode(GameMode.SURVIVAL);
        // Opcjonalnie teleportuj gracza do jego ostatniej lokalizacji lub spawnu
        // player.teleport(player.getWorld().getSpawnLocation());
        // Inne ustawienia, np. usunięcie efektów wizualnych
    }

    /**
     * Haszuje podane hasło przy użyciu SHA-256.
     * @param password Hasło do zaszyfrowania.
     * @return Zaszyfrowane hasło w formacie Base64.r
     */
    private String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Błąd podczas haszowania hasła: " + e.getMessage());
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
     * @param title Główny tekst title.
     * @param subtitle Podtytuł title.
     */
    private void sendTitle(Player player, Component title, Component subtitle) {
        Title.Times times = Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(2000), Duration.ofMillis(500));
        Title fullTitle = Title.title(title, subtitle, times);
        player.showTitle(fullTitle);
    }
}
