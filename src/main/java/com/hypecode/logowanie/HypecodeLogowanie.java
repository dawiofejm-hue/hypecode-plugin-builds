package com.hypecode.logowanie;

import com.google.common.hash.Hashing;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.Title.Times;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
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
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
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
    private Component serverNameComponent;
    private long loginTimeoutSeconds;
    private boolean enablePremiumLogin;
    private boolean isOnlineMode;
    private final Map<UUID, Long> playerJoinTimes = new ConcurrentHashMap<>(); // Track join times for kick task
    private BukkitTask loginTimeoutTask;

    // MiniMessage z obsługą kodów '&' i poprawioną składnią dla 1.21.4
    // .systemMessage() i .postProcessor(text -> text.replace()
    private MiniMessage miniMessage;

    @Override
    public void onEnable() {
        // Sprawdzenie trybu online serwera
        this.isOnlineMode = Bukkit.getServer().getOnlineMode();

        // Inicjalizacja MiniMessage
        this.miniMessage = MiniMessage.miniMessage(); // Create a new instance without custom resolvers for now

        // Save default config if not exists
        saveDefaultConfig();

        // Load configuration
        reloadConfigCustom();

        // Register events
        getServer().getPluginManager().registerEvents(this, this);

        // Register commands
        Objects.requireNonNull(getCommand("register")).setExecutor(this);
        Objects.requireNonNull(getCommand("login")).setExecutor(this);

        // Load player data
        loadPlayerData();

        // Start login timeout task
        startLoginTimeoutTask();

        getLogger().info("HypecodeLogowanie has been enabled!");
    }

    @Override
    public void onDisable() {
        // Save player data
        savePlayerData();

        // Cancel login timeout task if running
        if (loginTimeoutTask != null && !loginTimeoutTask.isCancelled()) {
            loginTimeoutTask.cancel();
        }

        getLogger().info("HypecodeLogowanie has been disabled!");
    }

    private void reloadConfigCustom() {
        // Load config values
        reloadConfig(); // Reloads the standard config.yml
        this.serverNameComponent = parseMiniMessage(getConfig().getString("messages.server-name", "&a&lHYPE&F&lCODE"));
        this.loginTimeoutSeconds = getConfig().getLong("settings.login-timeout-seconds", 120);
        this.enablePremiumLogin = getConfig().getBoolean("settings.enable-premium-login", false);
    }

    private void loadPlayerData() {
        dataFile = new File(getDataFolder(), "playerdata.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Could not create playerdata.yml: " + e.getMessage());
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);

        if (dataConfig.isConfigurationSection("players")) {
            for (String uuidString : Objects.requireNonNull(dataConfig.getConfigurationSection("players")).getKeys(false)) {
                String password = dataConfig.getString("players." + uuidString);
                if (password != null) {
                    playerPasswords.put(uuidString, password);
                }
            }
        }
        getLogger().info("Loaded " + playerPasswords.size() + " registered players.");
    }

    private void savePlayerData() {
        if (dataConfig == null) return;

        dataConfig.set("players", null); // Clear existing data to prevent duplicates
        for (Map.Entry<String, String> entry : playerPasswords.entrySet()) {
            dataConfig.set("players." + entry.getKey(), entry.getValue());
        }

        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            getLogger().severe("Could not save playerdata.yml: " + e.getMessage());
        }
        getLogger().info("Saved " + playerPasswords.size() + " registered players.");
    }

    private Component parseMiniMessage(String message) {
        // This allows using MiniMessage for color codes, and also translates legacy '&' codes
        // The TagResolver.standard() does not convert legacy codes. We need to do it manually.
        // Adventure 4.x has no direct API for '&' to MiniMessage conversion in MiniMessage class.
        // We convert it to a format that MiniMessage can then parse correctly.
        String adventureFormatted = message.replace("&", "§"); // Convert & to § for legacy support
        return miniMessage.deserialize(adventureFormatted, TagResolver.standard());
    }

    private void sendMessage(Player player, String messagePath) {
        String message = getConfig().getString(messagePath);
        if (message != null) {
            player.sendMessage(serverNameComponent.append(miniMessage.deserialize(" <white>> <reset>").append(parseMiniMessage(message))));
        }
    }

    private void sendPrefixedMessage(Player player, Component component) {
        player.sendMessage(serverNameComponent.append(miniMessage.deserialize(" <white>> <reset>")).append(component));
    }

    private String hashPassword(String password) {
        return Hashing.sha256().hashString(password, StandardCharsets.UTF_8).toString();
    }

    private void startLoginTimeoutTask() {
        if (loginTimeoutTask != null && !loginTimeoutTask.isCancelled()) {
            loginTimeoutTask.cancel();
        }
        loginTimeoutTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            long currentTime = System.currentTimeMillis();
            for (Map.Entry<UUID, Long> entry : playerJoinTimes.entrySet()) {
                UUID playerUUID = entry.getKey();
                long joinTime = entry.getValue();
                if (currentTime - joinTime >= loginTimeoutSeconds * 1000) {
                    Player player = Bukkit.getPlayer(playerUUID);
                    if (player != null && !loggedInPlayers.contains(playerUUID)) {
                        // Kick player if they haven't logged in within the timeout
                        player.kick(parseMiniMessage(getConfig().getString("messages.kick-timeout", "<red>Nie zalogowano w czasie. Zostajesz wyrzucony.")));
                        playerJoinTimes.remove(playerUUID);
                    }
                }
            }
        }, 20L, 20L); // Run every second
    }


    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Tylko gracze mogą używać tej komendy.");
            return true;
        }

        if (command.getName().equalsIgnoreCase("register")) {
            if (loggedInPlayers.contains(player.getUniqueId())) {
                sendMessage(player, "messages.already-logged-in");
                return true;
            }
            if (playerPasswords.containsKey(player.getUniqueId().toString())) {
                sendMessage(player, "messages.already-registered");
                return true;
            }
            if (args.length != 2) {
                sendMessage(player, "messages.register-usage");
                return true;
            }
            if (!args[0].equals(args[1])) {
                sendMessage(player, "messages.passwords-mismatch");
                return true;
            }

            String hashedPassword = hashPassword(args[0]);
            playerPasswords.put(player.getUniqueId().toString(), hashedPassword);
            savePlayerData();

            loggedInPlayers.add(player.getUniqueId());
            playerJoinTimes.remove(player.getUniqueId()); // Remove from timeout list

            sendPrefixedMessage(player, parseMiniMessage(getConfig().getString("messages.register-success", "<green>Pomyślnie zarejestrowano i zalogowano!")));
            showLoginTitle(player, false); // false for non-premium login title
            return true;

        } else if (command.getName().equalsIgnoreCase("login")) {
            if (loggedInPlayers.contains(player.getUniqueId())) {
                sendMessage(player, "messages.already-logged-in");
                return true;
            }
            if (!playerPasswords.containsKey(player.getUniqueId().toString())) {
                sendMessage(player, "messages.not-registered");
                return true;
            }
            if (args.length != 1) {
                sendMessage(player, "messages.login-usage");
                return true;
            }

            String storedPasswordHash = playerPasswords.get(player.getUniqueId().toString());
            String enteredPasswordHash = hashPassword(args[0]);

            if (storedPasswordHash.equals(enteredPasswordHash)) {
                loggedInPlayers.add(player.getUniqueId());
                playerJoinTimes.remove(player.getUniqueId()); // Remove from timeout list

                sendPrefixedMessage(player, parseMiniMessage(getConfig().getString("messages.login-success", "<green>Pomyślnie zalogowano!")));
                showLoginTitle(player, false); // false for non-premium login title
            } else {
                sendMessage(player, "messages.login-failed");
            }
            return true;
        }

        return false;
    }

    // Prevent interaction for unlogged players
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            if (event.hasChangedBlock() || event.hasChangedOrientation()) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), "messages.not-logged-in-action");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), "messages.not-logged-in-action");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), "messages.not-logged-in-action");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), "messages.not-logged-in-action");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), "messages.not-logged-in-action");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
            sendMessage(player, "messages.not-logged-in-action");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
            sendMessage(player, "messages.not-logged-in-action");
        }
        if (event.getEntity() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityTargetLivingEntity(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!loggedInPlayers.contains(player.getUniqueId())) {
            String command = event.getMessage().split(" ")[0].toLowerCase();
            // Allow /register and /login commands, but block all others
            if (!(command.equals("/register") || command.equals("/login"))) {
                event.setCancelled(true);
                sendMessage(player, "messages.not-logged-in-action");
            }
        }
    }

    // Player Join/Quit handlers
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        // This event runs asynchronously before player fully joins
        UUID playerUUID = event.getUniqueId();
        String playerName = event.getName();

        // Premium Login Logic
        if (enablePremiumLogin) {
            if (isOnlineMode) {
                // Server is online-mode, premium players are handled automatically by Minecraft's authentication
                // However, if they have a password registered, they still need to log in manually.
                if (!playerPasswords.containsKey(playerUUID.toString())) {
                    // If server is online-mode and premium login is enabled, and player has no password, they are auto-logged
                    getLogger().info(playerName + " (" + playerUUID + ") automatically logged in (online-mode premium). No password set.");
                    loggedInPlayers.add(playerUUID); // Mark as logged in before PlayerJoinEvent
                    // No message/title here, as PlayerJoinEvent handles it for all players.
                } else {
                    // Player has a registered password, they still need to login manually.
                    getLogger().info(playerName + " (" + playerUUID + ") requires manual login (online-mode premium, password set).");
                }
            } else { // Server is offline-mode
                // In offline-mode, we check if the UUID is a 'premium' UUID (from Mojang) or an 'offline' UUID.
                // If the player UUID matches a premium UUID (e.g., from a premium launcher) AND they don't have a registered password,
                // we can auto-log them in as a premium user.
                // This is a simplified check for premium status by comparing UUID with potential offline-mode UUID.
                // Note: Real premium checks usually involve contacting Mojang API, which is outside the scope here.

                // Simplified check: If player has a 'true' UUID (not an offline-mode UUID) and no password set
                // This requires a way to distinguish 'premium' UUIDs from 'offline-mode' UUIDs. A reliable way is not trivial.
                // For demonstration, let's assume if player has a password registered, they are treated as non-premium or already registered.

                // If player is premium-like (e.g., UUID comes from a premium source) and has no password registered, auto-login.
                // This logic is tricky for offline-mode servers. Let's simplify: if player has a registered password, they must login.
                // If no password and premium login is enabled, they are treated as premium. This relies on the launcher sending correct UUID.

                if (!playerPasswords.containsKey(playerUUID.toString())) {
                    // This is highly insecure for offline mode. A true premium check would involve something like AuthMe's logic
                    // based on if UUID equals offline UUID. For simplicity, we just check if no password exists.
                    // If this was a robust plugin, we'd compare playerUUID with UUID.nameUUIDFromBytes(("OfflinePlayer:" + playerName).getBytes(StandardCharsets.UTF_8))
                    // If they are different, it implies a 'premium' UUID.

                    // Example: If UUID is NOT an offline UUID, then it's a premium connection attempt.
                    UUID offlineUUID = UUID.nameUUIDFromBytes(("OfflinePlayer:" + playerName).getBytes(StandardCharsets.UTF_8));
                    if (!playerUUID.equals(offlineUUID)) {
                        // Player is connecting with a 'premium' UUID in offline-mode server
                        getLogger().info(playerName + " (" + playerUUID + ") automatically logged in (offline-mode premium, no password set).");
                        loggedInPlayers.add(playerUUID);
                    } else {
                        // Player has an offline UUID, means they are connecting as offline-mode, requires registration.
                        getLogger().info(playerName + " (" + playerUUID + ") requires registration (offline-mode non-premium).");
                    }
                } else {
                    // Player has a password, must login manually.
                    getLogger().info(playerName + " (" + playerUUID + ") requires manual login (offline-mode, password set).");
                }
            }
        }
    }


    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerUUID = player.getUniqueId();

        event.joinMessage(null); // Suppress default join message

        playerJoinTimes.put(playerUUID, System.currentTimeMillis()); // Track join time

        if (loggedInPlayers.contains(playerUUID)) {
            // Player was auto-logged in (e.g., premium without password)
            sendPrefixedMessage(player, parseMiniMessage(getConfig().getString("messages.auto-login-premium", "<green>Zalogowano automatycznie jako konto PREMIUM.")));
            showLoginTitle(player, true); // true for premium login title
        } else if (playerPasswords.containsKey(playerUUID.toString())) {
            // Player is registered but not logged in
            sendPrefixedMessage(player, parseMiniMessage(getConfig().getString("messages.prompt-login", "<red>Zarejestrowano. Zaloguj się komendą /login <hasło>.")));
        } else {
            // Player is not registered
            sendPrefixedMessage(player, parseMiniMessage(getConfig().getString("messages.prompt-register", "<red>Nie zarejestrowano. Zarejestruj się komendą /register <hasło> <hasło>.")));
        }

        // Additional security measure: teleport player to spawn or a safe location
        // Not implemented here, but typically done to prevent spawn killing or exploiting.
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerUUID = event.getPlayer().getUniqueId();
        loggedInPlayers.remove(playerUUID);
        playerJoinTimes.remove(playerUUID);
        event.quitMessage(null); // Suppress default quit message
    }

    private void showLoginTitle(Player player, boolean isPremium) {
        Component titleComponent;
        Component subtitleComponent;

        Times times = Title.Times.times(Duration.ofSeconds(1), Duration.ofSeconds(3), Duration.ofSeconds(1));

        if (isPremium) {
            titleComponent = parseMiniMessage(getConfig().getString("messages.titles.login-premium-title", "<gradient:#FF0000:#FFFF00>Witaj na serwerze!</gradient>"));
            subtitleComponent = parseMiniMessage(getConfig().getString("messages.titles.login-premium-subtitle", "<white>Zalogowano z konta <green>PREMIUM</green></white>"));
        } else {
            titleComponent = parseMiniMessage(getConfig().getString("messages.titles.login-nopremium-title", "<gradient:#FF0000:#FFFF00>Witaj na serwerze!</gradient>"));
            subtitleComponent = parseMiniMessage(getConfig().getString("messages.titles.login-nopremium-subtitle", "<white>Zalogowano z konta <red>NO-PREMIUM</red></white>"));
        }

        Title title = Title.title(titleComponent, subtitleComponent, times);
        player.showTitle(title);
    }

    private void showRegisterTitle(Player player) {
        Times times = Title.Times.times(Duration.ofSeconds(1), Duration.ofSeconds(3), Duration.ofSeconds(1));
        Component titleComponent = parseMiniMessage(getConfig().getString("messages.titles.register-title", "&d&lREJESTRACJA"));
        Component subtitleComponent = parseMiniMessage(getConfig().getString("messages.titles.register-subtitle", "&fPomyślnie Założono &a&lKonto"));
        Title title = Title.title(titleComponent, subtitleComponent, times);
        player.showTitle(title);
    }
}
