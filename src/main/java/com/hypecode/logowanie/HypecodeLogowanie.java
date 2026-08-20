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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class HypecodeLogowanie extends JavaPlugin implements Listener {

    // Using UUID for online mode, and String (player name) for offline mode for registered non-premium players.
    // Premium players in offline mode with enablePremiumLogin will use their online UUID for registration key if they register.
    private final Map<String, String> playerPasswords = new ConcurrentHashMap<>(); // Key is UUID.toString() or Player.getName() (lowercase)
    private final Set<UUID> loggedInPlayers = ConcurrentHashMap.newKeySet();
    private File dataFile;
    private YamlConfiguration dataConfig;
    private String serverName;
    private long loginTimeoutSeconds;
    private boolean enablePremiumLogin;
    private boolean isOnlineMode;
    private Set<String> premiumPlayerNames = ConcurrentHashMap.newKeySet(); // For offline mode with premium login
    private final Map<UUID, Long> playerJoinTimes = new ConcurrentHashMap<>(); // Track join times for kick task
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    private String premiumKickMessage;
    private String loginTitlePremium;
    private String loginSubtitlePremium;
    private String loginTitleNoPremium;
    private String loginSubtitleNoPremium;
    private String registerTitle;
    private String registerSubtitle;

    @Override
    public void onEnable() {
        // Save default config if it doesn't exist
        saveDefaultConfig();

        // Load custom messages and settings
        serverName = getConfig().getString("messages.server-name", "&a&lHYPE&F&lCODE");
        premiumKickMessage = getConfig().getString("messages.premium-kick", "<red>Nie możesz zalogować się na konto premium w trybie offline. Proszę użyć konta non-premium.");
        loginTitlePremium = getConfig().getString("messages.titles.login-premium-title", "<gradient:#FF0000:#FFFF00>Witaj na serwerze!</gradient>");
        loginSubtitlePremium = getConfig().getString("messages.titles.login-premium-subtitle", "<white>Zalogowano z konta <green>PREMIUM</green></white>");
        loginTitleNoPremium = getConfig().getString("messages.titles.login-nopremium-title", "<gradient:#FF0000:#FFFF00>Witaj na serwerze!</gradient>");
        loginSubtitleNoPremium = getConfig().getString("messages.titles.login-nopremium-subtitle", "<white>Zalogowano z konta <red>NO-PREMIUM</red></white>");
        registerTitle = getConfig().getString("messages.titles.register-title", "&d&lREJESTRACJA");
        registerSubtitle = getConfig().getString("messages.titles.register-subtitle", "&fPomyslnie Zalozono &a&lKonto");

        loginTimeoutSeconds = getConfig().getLong("settings.login-timeout-seconds", 120);
        enablePremiumLogin = getConfig().getBoolean("settings.enable-premium-login", false);
        isOnlineMode = Bukkit.getServer().getOnlineMode();
        premiumPlayerNames.addAll(getConfig().getStringList("settings.premium-players").stream()
                .map(String::toLowerCase)
                .collect(Collectors.toSet()));

        // Initialize data file and load passwords
        dataFile = new File(getDataFolder(), "data.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Could not create data.yml: " + e.getMessage());
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        loadPasswords();

        // Register events and commands
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("register")).setExecutor(this);
        Objects.requireNonNull(getCommand("login")).setExecutor(this);

        getLogger().info("HypecodeLogowanie has been enabled!");

        // Start kick task
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Map.Entry<UUID, Long> entry : playerJoinTimes.entrySet()) {
                UUID playerUuid = entry.getKey();
                long joinTime = entry.getValue();

                if (!loggedInPlayers.contains(playerUuid) && System.currentTimeMillis() - joinTime >= loginTimeoutSeconds * 1000L) {
                    Player player = Bukkit.getPlayer(playerUuid);
                    if (player != null) {
                        player.kick(miniMessage.deserialize("<red>Upłynął czas na zalogowanie/rejestrację!"));
                        playerJoinTimes.remove(playerUuid);
                    }
                }
            }
        }, 0L, 20L); // Run every second
    }

    @Override
    public void onDisable() {
        savePasswords();
        getLogger().info("HypecodeLogowanie has been disabled!");
    }

    private void loadPasswords() {
        if (dataConfig.contains("passwords")) {
            for (String key : Objects.requireNonNull(dataConfig.getConfigurationSection("passwords")).getKeys(false)) {
                playerPasswords.put(key, dataConfig.getString("passwords." + key));
            }
        }
        getLogger().info("Loaded " + playerPasswords.size() + " registered accounts.");
    }

    private void savePasswords() {
        dataConfig.set("passwords", playerPasswords);
        try {
            dataConfig.save(dataFile);
            getLogger().info("Saved " + playerPasswords.size() + " registered accounts.");
        } catch (IOException e) {
            getLogger().severe("Could not save data.yml: " + e.getMessage());
        }
    }

    private String hashPassword(String password) {
        // Using SHA-256 for password hashing
        return Hashing.sha256()
                .hashString(password, StandardCharsets.UTF_8)
                .toString();
    }

    private Component getPrefixedMessage(String message) {
        return miniMessage.deserialize(serverName + " <gray>\u00BB</gray> " + message);
    }

    /**
     * Determines the registration key for a player. In online mode, this is always the player's UUID string.
     * In offline mode:
     * - If premium login is enabled and the player is on the premium list, use their online UUID string.
     * - Otherwise (non-premium in offline mode), use their lowercase name.
     */
    private String getRegistrationKey(Player player) {
        if (isOnlineMode) {
            return player.getUniqueId().toString();
        } else {
            String playerNameLower = player.getName().toLowerCase();
            if (enablePremiumLogin && premiumPlayerNames.contains(playerNameLower)) {
                // For offline premium players, use their *online* UUID for consistency if they were premium.
                // This ensures that if they ever connect in online mode, their password is still linked.
                // Note: getOfflinePlayer().getUniqueId() returns the UUID that *would* be assigned in online-mode.
                return Bukkit.getOfflinePlayer(player.getName()).getUniqueId().toString();
            } else {
                // For non-premium offline players, use their current offline UUID (generated from name) for consistency.
                return player.getUniqueId().toString();
            }
        }
    }

    // This method determines the key to look up passwords from the playerPasswords map.
    // In offline mode, the player.getUniqueId() *is* the offline UUID, so we need to be careful
    // about matching it to a premium player's *online* UUID stored as the registration key.
    private String getLookupKey(Player player) {
        if (isOnlineMode) {
            return player.getUniqueId().toString();
        } else {
            String playerNameLower = player.getName().toLowerCase();
            if (enablePremiumLogin && premiumPlayerNames.contains(playerNameLower)) {
                // If this is a premium player in offline mode, we should look for their online UUID.
                return Bukkit.getOfflinePlayer(player.getName()).getUniqueId().toString();
            } else {
                // For non-premium players in offline mode, we look for their actual offline UUID.
                return player.getUniqueId().toString();
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(getPrefixedMessage("<red>Tylko gracze mogą używać tej komendy."));
            return true;
        }

        // Allow commands only if not logged in
        if (loggedInPlayers.contains(player.getUniqueId())) {
            player.sendMessage(getPrefixedMessage("<green>Jesteś już zalogowany."));
            return true;
        }

        String registrationKey = getRegistrationKey(player);
        String lookupKey = getLookupKey(player);

        if (command.getName().equalsIgnoreCase("register")) {
            if (args.length != 2) {
                player.sendMessage(getPrefixedMessage("<red>Użycie: /register <hasło> <powtórz_hasło>"));
                return true;
            }

            String password = args[0];
            String confirmPassword = args[1];

            if (!password.equals(confirmPassword)) {
                player.sendMessage(getPrefixedMessage("<red>Hasła nie są zgodne."));
                return true;
            }

            if (password.length() < 6) { // Minimum password length
                player.sendMessage(getPrefixedMessage("<red>Hasło musi mieć co najmniej 6 znaków."));
                return true;
            }

            if (playerPasswords.containsKey(lookupKey)) {
                player.sendMessage(getPrefixedMessage("<red>Jesteś już zarejestrowany. Użyj /login."));
                return true;
            }

            playerPasswords.put(registrationKey, hashPassword(password)); // Use registrationKey for saving
            loggedInPlayers.add(player.getUniqueId());
            playerJoinTimes.remove(player.getUniqueId()); // Remove from kick queue
            savePasswords();

            // Send registration title
            player.showTitle(Title.title(
                    miniMessage.deserialize(registerTitle),
                    miniMessage.deserialize(registerSubtitle),
                    Times.times(Duration.ofMillis(500), Duration.ofMillis(3000), Duration.ofMillis(500))
            ));
            player.sendMessage(getPrefixedMessage("<green>Zarejestrowano pomyślnie! Zalogowano automatycznie."));
            return true;

        } else if (command.getName().equalsIgnoreCase("login")) {
            if (args.length != 1) {
                player.sendMessage(getPrefixedMessage("<red>Użycie: /login <hasło>"));
                return true;
            }

            String password = args[0];

            if (!playerPasswords.containsKey(lookupKey)) {
                player.sendMessage(getPrefixedMessage("<red>Nie jesteś zarejestrowany. Użyj /register."));
                return true;
            }

            if (playerPasswords.get(lookupKey).equals(hashPassword(password))) {
                loggedInPlayers.add(player.getUniqueId());
                playerJoinTimes.remove(player.getUniqueId()); // Remove from kick queue

                boolean isPremium = isOnlineMode || (enablePremiumLogin && premiumPlayerNames.contains(player.getName().toLowerCase()));

                if (isPremium) {
                    player.showTitle(Title.title(
                            miniMessage.deserialize(loginTitlePremium),
                            miniMessage.deserialize(loginSubtitlePremium),
                            Times.times(Duration.ofMillis(500), Duration.ofMillis(3000), Duration.ofMillis(500))
                    ));
                    player.sendMessage(getPrefixedMessage("<green>Zalogowano jako gracz premium!"));
                } else {
                    player.showTitle(Title.title(
                            miniMessage.deserialize(loginTitleNoPremium),
                            miniMessage.deserialize(loginSubtitleNoPremium),
                            Times.times(Duration.ofMillis(500), Duration.ofMillis(3000), Duration.ofMillis(500))
                    ));
                    player.sendMessage(getPrefixedMessage("<green>Zalogowano jako gracz non-premium!"));
                }
            } else {
                player.sendMessage(getPrefixedMessage("<red>Błędne hasło."));
            }
            return true;
        }
        return false;
    }

    @EventHandler
    public void onAsyncPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        // This event runs BEFORE the player fully joins, allowing us to kick before PlayerJoinEvent.
        // It's primarily for server-level authentication decisions, not plugin-level password checks.
        // We'll use it to handle specific offline-mode premium kick scenarios.

        if (isOnlineMode || !enablePremiumLogin) {
            // If server is online mode or premium login is disabled, no special pre-login handling needed.
            return;
        }

        // Server is in offline mode, and enablePremiumLogin is true.
        String playerNameLower = event.getName().toLowerCase();

        if (!premiumPlayerNames.contains(playerNameLower)) {
            // This is a non-premium player in offline mode. Let them join, PlayerJoinEvent will handle login/registration.
            return;
        }

        // This is a premium player (from config list) trying to join in offline mode.
        // We need to check if they have a password registered under their *online* UUID.
        // If they do, they are expected to log in via /login. If not, they can be auto-logged in.
        UUID onlineUuid = Bukkit.getOfflinePlayer(event.getName()).getUniqueId(); // This gets the UUID that *would* be assigned in online-mode.

        if (playerPasswords.containsKey(onlineUuid.toString())) {
            // Player has a registered password using their online UUID. They must log in manually.
            // We allow them to join, and PlayerJoinEvent will prompt them.
            // getLogger().info("Offline premium player " + event.getName() + " has a password. Will need to login manually.");
            return;
        }

        // If we reach here, it's an offline premium player from the config list,
        // and they do NOT have a password registered under their online UUID.
        // They will be automatically logged in in PlayerJoinEvent.
        // getLogger().info("Offline premium player " + event.getName() + " recognized, no password. Will be auto-logged in.");
    }


    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerUuid = player.getUniqueId();
        String playerNameLower = player.getName().toLowerCase();

        event.joinMessage(null); // Hide default join message

        playerJoinTimes.put(playerUuid, System.currentTimeMillis());

        // Determine keys for this player
        String registrationKey = getRegistrationKey(player); // Key to use if player registers
        String lookupKey = getLookupKey(player);             // Key to use to check if player is registered

        boolean isCurrentlyPremium = isOnlineMode || (enablePremiumLogin && premiumPlayerNames.contains(playerNameLower));

        // Auto-login logic for premium players (if enabled and no password registered)
        if (isCurrentlyPremium) {
            if (!playerPasswords.containsKey(lookupKey)) {
                // Player is premium (online mode OR offline mode & premium list) AND has no password registered.
                loggedInPlayers.add(playerUuid);
                playerJoinTimes.remove(playerUuid); // Remove from kick queue
                player.sendMessage(getPrefixedMessage("<green>Zostałeś automatycznie zalogowany jako gracz premium!"));
                player.showTitle(Title.title(
                        miniMessage.deserialize(loginTitlePremium),
                        miniMessage.deserialize(loginSubtitlePremium),
                        Times.times(Duration.ofMillis(500), Duration.ofMillis(3000), Duration.ofMillis(500))
                ));
                return; // Player is logged in, no further action needed
            }
        }

        // If not auto-logged in, check if they need to register or log in.
        if (!loggedInPlayers.contains(playerUuid)) {
            if (playerPasswords.containsKey(lookupKey)) {
                player.sendMessage(getPrefixedMessage("<yellow>Witaj ponownie! Proszę, zaloguj się: <white>/login <hasło>"));
            } else {
                player.sendMessage(getPrefixedMessage("<yellow>Witaj na serwerze! Zarejestruj się: <white>/register <hasło> <powtórz_hasło>"));
            }
            player.sendMessage(getPrefixedMessage(String.format("<red>Masz %d sekund na zalogowanie/rejestrację!</red>", loginTimeoutSeconds)));
        }
    }


    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        event.quitMessage(null); // Hide default quit message
        loggedInPlayers.remove(player.getUniqueId());
        playerJoinTimes.remove(player.getUniqueId());
    }

    // --- Prevent actions when not logged in ---

    private void denyAction(Player player) {
        if (!loggedInPlayers.contains(player.getUniqueId())) {
            player.sendMessage(getPrefixedMessage("<red>Musisz się zalogować/zarejestrować, aby to zrobić!"));
        }
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            if (event.hasChangedBlock()) { // Only cancel if they actually change block
                event.setCancelled(true);
                denyAction(event.getPlayer());
            }
        }
    }

    @EventHandler
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            String command = event.getMessage().toLowerCase().split(" ")[0];
            if (!(command.equals("/register") || command.equals("/login"))) {
                event.setCancelled(true);
                denyAction(event.getPlayer());
            }
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            denyAction(event.getPlayer());
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            denyAction(event.getPlayer());
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            denyAction(event.getPlayer());
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
            denyAction(player);
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            denyAction(event.getPlayer());
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            denyAction(event.getPlayer());
        }
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
            denyAction(player);
        }
        if (event.getEntity() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityTargetLivingEntity(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }
}