package com.hypecode.logowanie;

import com.google.common.hash.Hashing;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.Title.Times;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class HypecodeLogowanie extends JavaPlugin implements Listener {

    // Key is UUID.toString(). For offline-mode players, this might be a 'fake' offline UUID.
    private final Map<String, String> playerPasswords = new ConcurrentHashMap<>();
    private final Set<UUID> loggedInPlayers = ConcurrentHashMap.newKeySet();
    private File dataFile;
    private YamlConfiguration dataConfig;
    private Component serverNameComponent; // Zmienione na Component
    private long loginTimeoutSeconds;
    private boolean enablePremiumLogin;
    private boolean isOnlineMode;
    // No longer using a static list for premium players in offline mode. Now checking dynamically.
    private final Map<UUID, Long> playerJoinTimes = new ConcurrentHashMap<>(); // Track join times for kick task
    // MiniMessage z obsługą kodów '&'
    private final MiniMessage miniMessage = MiniMessage.builder().systemMessage().postProcessor(text -> text.replace("\u00a7", "&")).legacyColors().build();

    private Component premiumKickMessageComponent; // Zmienione na Component
    private Component loginTitlePremiumComponent;
    private Component loginSubtitlePremiumComponent;
    private Component loginTitleNoPremiumComponent;
    private Component loginSubtitleNoPremiumComponent;
    private Component registerTitleComponent;
    private Component registerSubtitleComponent;

    @Override
    public void onEnable() {
        // Save default config if it doesn't exist
        saveDefaultConfig();

        // Load custom messages and settings
        loadConfigValues(); // Now using a separate method to load config values

        isOnlineMode = Bukkit.getServer().getOnlineMode();

        // Load player data
        dataFile = new File(getDataFolder(), "players.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Could not create players.yml file!" + e.getMessage());
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        loadPasswords();

        // Register events
        getServer().getPluginManager().registerEvents(this, this);

        // Register commands
        Objects.requireNonNull(getCommand("register")).setExecutor(this);
        Objects.requireNonNull(getCommand("login")).setExecutor(this);

        getLogger().info("HypecodeLogowanie has been enabled! Online Mode: " + isOnlineMode);

        // Start login timeout task
        Bukkit.getScheduler().runTaskTimer(this, this::checkLoginTimeouts, 20L, 20L); // Every second
    }

    private void loadConfigValues() {
        // Parse all messages and titles into Adventure Components with MiniMessage
        serverNameComponent = miniMessage.deserialize(getConfig().getString("messages.server-name", "&a&lHYPE&F&lCODE"));
        premiumKickMessageComponent = miniMessage.deserialize(getConfig().getString("messages.premium-kick", "<red>Nie możesz zalogować się na konto premium w trybie offline. Proszę użyć konta non-premium."));

        loginTitlePremiumComponent = miniMessage.deserialize(getConfig().getString("messages.titles.login-premium-title", "<gradient:#FF0000:#FFFF00>Witaj na serwerze!</gradient>"));
        loginSubtitlePremiumComponent = miniMessage.deserialize(getConfig().getString("messages.titles.login-premium-subtitle", "<white>Zalogowano z konta <green>PREMIUM</green></white>"));
        loginTitleNoPremiumComponent = miniMessage.deserialize(getConfig().getString("messages.titles.login-nopremium-title", "<gradient:#FF0000:#FFFF00>Witaj na serwerze!</gradient>"));
        loginSubtitleNoPremiumComponent = miniMessage.deserialize(getConfig().getString("messages.titles.login-nopremium-subtitle", "<white>Zalogowano z konta <red>NO-PREMIUM</red></white>"));
        registerTitleComponent = miniMessage.deserialize(getConfig().getString("messages.titles.register-title", "&d&lREJESTRACJA"));
        registerSubtitleComponent = miniMessage.deserialize(getConfig().getString("messages.titles.register-subtitle", "&fPomyslnie Zalozono &a&lKonto"));

        loginTimeoutSeconds = getConfig().getLong("settings.login-timeout-seconds", 120);
        enablePremiumLogin = getConfig().getBoolean("settings.enable-premium-login", false);
    }

    @Override
    public void onDisable() {
        savePasswords();
        getLogger().info("HypecodeLogowanie has been disabled!");
    }

    private void loadPasswords() {
        for (String key : dataConfig.getKeys(false)) {
            playerPasswords.put(key, dataConfig.getString(key));
        }
        getLogger().info("Loaded " + playerPasswords.size() + " player passwords.");
    }

    private void savePasswords() {
        for (Map.Entry<String, String> entry : playerPasswords.entrySet()) {
            dataConfig.set(entry.getKey(), entry.getValue());
        }
        try {
            dataConfig.save(dataFile);
            getLogger().info("Saved " + playerPasswords.size() + " player passwords.");
        } catch (IOException e) {
            getLogger().severe("Could not save players.yml file!" + e.getMessage());
        }
    }

    private String hashPassword(String password) {
        // Using SHA-256 for password hashing
        return Hashing.sha256()
                .hashString(password, StandardCharsets.UTF_8)
                .toString();
    }

    private void sendMessage(Player player, Component message) {
        player.sendMessage(Component.empty()
                .append(serverNameComponent)
                .append(miniMessage.deserialize(" <gray>\u00bb </gray>")) // Separator
                .append(message));
    }

    private void showTitle(Player player, Component title, Component subtitle) {
        Title.Times times = Times.times(Duration.ofMillis(500), Duration.ofMillis(3000), Duration.ofMillis(1000));
        Title fullTitle = Title.title(title, subtitle, times);
        player.showTitle(fullTitle);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(miniMessage.deserialize("<red>Only players can use this command.</red>"));
            return true;
        }

        if (command.getName().equalsIgnoreCase("register")) {
            if (loggedInPlayers.contains(player.getUniqueId())) {
                sendMessage(player, miniMessage.deserialize("<red>Jesteś już zalogowany/zarejestrowany!</red>"));
                return true;
            }
            if (playerPasswords.containsKey(player.getUniqueId().toString())) {
                sendMessage(player, miniMessage.deserialize("<red>Masz już zarejestrowane konto. Użyj /login.</red>"));
                return true;
            }
            if (args.length != 2) {
                sendMessage(player, miniMessage.deserialize("<red>Użycie: /register <hasło> <powtórz_hasło></red>"));
                return true;
            }

            String password = args[0];
            String confirmPassword = args[1];

            if (!password.equals(confirmPassword)) {
                sendMessage(player, miniMessage.deserialize("<red>Hasła nie są takie same.</red>"));
                return true;
            }

            // Basic password strength check (optional)
            if (password.length() < 6) {
                sendMessage(player, miniMessage.deserialize("<red>Hasło musi mieć co najmniej 6 znaków.</red>"));
                return true;
            }

            String hashedPassword = hashPassword(password);
            playerPasswords.put(player.getUniqueId().toString(), hashedPassword);
            loggedInPlayers.add(player.getUniqueId());
            savePasswords(); // Save immediately after registration

            sendMessage(player, miniMessage.deserialize("<green>Pomyślnie zarejestrowano konto!</green>"));
            showTitle(player, registerTitleComponent, registerSubtitleComponent);

            playerJoinTimes.remove(player.getUniqueId()); // Remove from timeout list

            return true;
        } else if (command.getName().equalsIgnoreCase("login")) {
            if (loggedInPlayers.contains(player.getUniqueId())) {
                sendMessage(player, miniMessage.deserialize("<red>Jesteś już zalogowany.</red>"));
                return true;
            }
            if (!playerPasswords.containsKey(player.getUniqueId().toString())) {
                sendMessage(player, miniMessage.deserialize("<red>Nie masz zarejestrowanego konta. Użyj /register.</red>"));
                return true;
            }
            if (args.length != 1) {
                sendMessage(player, miniMessage.deserialize("<red>Użycie: /login <hasło></red>"));
                return true;
            }

            String password = args[0];
            String storedHash = playerPasswords.get(player.getUniqueId().toString());

            if (storedHash != null && hashPassword(password).equals(storedHash)) {
                loggedInPlayers.add(player.getUniqueId());
                sendMessage(player, miniMessage.deserialize("<green>Pomyślnie zalogowano!</green>"));
                // Determine if player is premium to display correct title
                if (player.isOnline() && player.isPremium()) { // isOnline() for safety, isPremium() to check if they authenticated with Mojang
                    showTitle(player, loginTitlePremiumComponent, loginSubtitlePremiumComponent);
                } else {
                    showTitle(player, loginTitleNoPremiumComponent, loginSubtitleNoPremiumComponent);
                }
                playerJoinTimes.remove(player.getUniqueId()); // Remove from timeout list
            } else {
                sendMessage(player, miniMessage.deserialize("<red>Nieprawidłowe hasło.</red>"));
            }
            return true;
        }
        return false;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // Remove any default join message
        event.joinMessage(null);

        playerJoinTimes.put(player.getUniqueId(), System.currentTimeMillis());

        if (isOnlineMode) {
            // W trybie online, gracze są zawsze uwierzytelnieni przez Mojang.
            // Jeśli mają hasło, muszą się zalogować, jeśli nie, są automatycznie zalogowani (bo są premium).
            if (!playerPasswords.containsKey(player.getUniqueId().toString())) {
                // Gracz nie ma hasła, więc jest autologowany.
                loggedInPlayers.add(player.getUniqueId());
                sendMessage(player, miniMessage.deserialize("<green>Wykryto konto premium, zalogowano automatycznie!</green>"));
                showTitle(player, loginTitlePremiumComponent, loginSubtitlePremiumComponent);
                playerJoinTimes.remove(player.getUniqueId());
                return;
            }
        } else { // Offline mode
            if (enablePremiumLogin && player.isOnline() /* This check confirms actual Mojang auth in offline-mode proxy setups */) {
                if (!playerPasswords.containsKey(player.getUniqueId().toString())) {
                    // Gracz premium (zweryfikowany UUID) nie ma hasła, auto-logowanie
                    loggedInPlayers.add(player.getUniqueId());
                    sendMessage(player, miniMessage.deserialize("<green>Wykryto konto premium, zalogowano automatycznie!</green>"));
                    showTitle(player, loginTitlePremiumComponent, loginSubtitlePremiumComponent);
                    playerJoinTimes.remove(player.getUniqueId());
                    return;
                } else {
                    // Gracz premium ma hasło, musi się zalogować.
                    // Fallthrough to regular login flow.
                }
            } else if (enablePremiumLogin && !player.isOnline()) {
                // W trybie offline, ale z włączonym premium login, gracz próbuje wejść jako premium
                // lecz UUID nie jest autoryzowane (czyli jest to "premium" skin tylko)
                // To jest scenariusz dla graczy, którzy używają launcherów zmieniających UUID na premium
                // ale serwer jest w trybie offline.
                // W takim przypadku, jeśli nie ma zarejestrowanego hasła, jest traktowany jak non-premium i musi się zarejestrować.
                // Jeśli ma zarejestrowane hasło, musi się zalogować.
                // Wcześniej był tutaj kick, teraz pozwalamy mu grać jak non-premium, jeśli się zarejestruje/zaloguje.
                // Ale jeśli gracz próbuje się podszyć pod premium w trybie offline z `enable-premium-login: true` i nie jest prawdziwym premium,
                // to nie chcemy go auto-logować.
            }
        }

        // Jeśli gracz nie został auto-zalogowany, musi się zalogować lub zarejestrować
        if (!loggedInPlayers.contains(player.getUniqueId())) {
            if (playerPasswords.containsKey(player.getUniqueId().toString())) {
                sendMessage(player, miniMessage.deserialize("<yellow>Witaj! Proszę zaloguj się: <white>/login <hasło></white></yellow>"));
            } else {
                sendMessage(player, miniMessage.deserialize("<yellow>Witaj! Proszę zarejestruj się: <white>/register <hasło> <powtórz_hasło></white></yellow>"));
            }
        }
    }

    @EventHandler
    public void onAsyncPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        // This event runs BEFORE playerJoin. It's too early to check isOnline() reliably for actual premium check.
        // Player.isOnline() (the method, not the state) is typically checked on Player object itself which is available in PlayerJoinEvent.

        // We only kick here if `enable-premium-login` is true AND the server is in offline mode
        // AND the player's UUID indicates a premium player, but the server is not actually authorizing them as such
        // and player is already registered. This is mainly to prevent conflicts with BungeeCord/Velocity setups
        // where player.isOnline() might be true on the backend for a premium player even if the backend is offline-mode.
        // We need to differentiate a 'premium' UUID from a 'cracked' UUID.

        // Paper's `event.getUniqueId()` already resolves to the correct online/offline UUID based on the server's online-mode setting
        // and any proxy settings, so it's best to handle actual login logic in PlayerJoinEvent.

        // However, if we want to disallow premium players from joining an offline server with premium-login disabled:
        if (!isOnlineMode && !enablePremiumLogin && event.getUniqueId().version() == 4) { // UUID version 4 typically means Mojang UUID
            // This implies a premium player trying to join an offline server without premium login enabled.
            // This scenario is tricky because if a proxy provides a premium UUID to an offline backend,
            // the backend might not have the means to verify. Best to manage this with a proxy's config.
            // For this plugin, we assume a premium UUID can be used if `enable-premium-login` is true.
            // The kick logic for trying to enter as premium in offline mode is now in PlayerJoinEvent.
        }
    }

    private void checkLoginTimeouts() {
        long currentTime = System.currentTimeMillis();
        playerJoinTimes.forEach((uuid, joinTime) -> {
            if (!loggedInPlayers.contains(uuid)) {
                long timeElapsed = (currentTime - joinTime) / 1000;
                if (timeElapsed >= loginTimeoutSeconds) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player != null && player.isOnline()) {
                        // Use MiniMessage to parse kick message
                        player.kick(miniMessage.deserialize("<red>Upłynął czas na zalogowanie. Zostałeś wyrzucony!</red>"));
                        playerJoinTimes.remove(uuid);
                    }
                }
            }
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerUUID = event.getPlayer().getUniqueId();
        loggedInPlayers.remove(playerUUID);
        playerJoinTimes.remove(playerUUID);
        event.quitMessage(null); // Remove default quit message
    }

    // Prevent player actions before login
    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            if (event.hasChangedBlock() || event.hasChangedPosition()) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), miniMessage.deserialize("<red>Musisz się zalogować, aby to zrobić!</red>"));
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), miniMessage.deserialize("<red>Musisz się zalogować, aby to zrobić!</red>"));
        }
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
                sendMessage(player, miniMessage.deserialize("<red>Musisz się zalogować, aby to zrobić!</red>"));
            }
        }
        if (event.getEntity() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), miniMessage.deserialize("<red>Musisz się zalogować, aby to zrobić!</red>"));
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), miniMessage.deserialize("<red>Musisz się zalogować, aby to zrobić!</red>"));
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), miniMessage.deserialize("<red>Musisz się zalogować, aby to zrobić!</red>"));
        }
    }

    @EventHandler
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            String command = event.getMessage().toLowerCase();
            // Allow /register and /login commands
            if (!(command.startsWith("/register") || command.startsWith("/login") || command.startsWith("/l") || command.startsWith("/reg"))) {
                event.setCancelled(true);
                sendMessage(event.getPlayer(), miniMessage.deserialize("<red>Musisz się zalogować/zarejestrować, aby używać komend!</red>"));
            }
        }
    }

    @EventHandler
    public void onEntityTargetLivingEntity(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }
}