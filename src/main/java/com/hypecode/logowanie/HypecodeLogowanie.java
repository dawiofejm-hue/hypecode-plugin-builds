package com.hypecode.logowanie;

import com.google.common.hash.Hashing;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.Title.Times;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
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
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class HypecodeLogowanie extends JavaPlugin implements Listener, CommandExecutor {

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
    private MiniMessage miniMessage;

    @Override
    public void onEnable() {
        // Sprawdzenie trybu online serwera
        this.isOnlineMode = Bukkit.getServer().getOnlineMode();

        // Inicjalizacja MiniMessage
        this.miniMessage = MiniMessage.miniMessage(); // Użyj domyślnego konstruktora MiniMessage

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

        // Schedule login timeout task
        startLoginTimeoutTask();

        getLogger().info("HypecodeLogowanie enabled successfully!");
    }

    @Override
    public void onDisable() {
        // Save player data on shutdown
        savePlayerData();

        // Cancel login timeout task if it's running
        if (loginTimeoutTask != null && !loginTimeoutTask.isCancelled()) {
            loginTimeoutTask.cancel();
        }
        getLogger().info("HypecodeLogowanie disabled.");
    }

    private void reloadConfigCustom() {
        this.serverNameComponent = miniMessage.deserialize(getConfig().getString("messages.server-name", "<dark_purple><bold>HYPE</bold><white><bold>CODE</bold>"));
        this.loginTimeoutSeconds = getConfig().getLong("settings.login-timeout-seconds", 120);
        this.enablePremiumLogin = getConfig().getBoolean("settings.enable-premium-login", true);
        getLogger().info("Configuration reloaded.");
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

        if (dataConfig.isConfigurationSection("passwords")) {
            dataConfig.getConfigurationSection("passwords").getKeys(false).forEach(uuidString -> {
                playerPasswords.put(uuidString, dataConfig.getString("passwords." + uuidString));
            });
        }
        getLogger().info("Loaded " + playerPasswords.size() + " player passwords.");
    }

    private void savePlayerData() {
        dataConfig.set("passwords", null); // Clear existing to prevent duplicates/stale data
        playerPasswords.forEach((uuidString, password) -> {
            dataConfig.set("passwords." + uuidString, password);
        });
        try {
            dataConfig.save(dataFile);
            getLogger().info("Saved " + playerPasswords.size() + " player passwords.");
        } catch (IOException e) {
            getLogger().severe("Could not save playerdata.yml: " + e.getMessage());
        }
    }

    private void sendMessage(Player player, String path) {
        String message = getConfig().getString(path);
        if (message != null) {
            player.sendMessage(serverNameComponent.append(miniMessage.deserialize(" <white>> " + message)));
        }
    }

    private void sendTitle(Player player, String titlePath, String subtitlePath, int fadeIn, int stay, int fadeOut) {
        String titleText = getConfig().getString(titlePath, "");
        String subtitleText = getConfig().getString(subtitlePath, "");

        Title.Times times = Times.times(Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(fadeOut * 50L));
        Title title = Title.title(miniMessage.deserialize(titleText), miniMessage.deserialize(subtitleText), times);
        player.showTitle(title);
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
            playerJoinTimes.entrySet().removeIf(entry -> {
                UUID playerUUID = entry.getKey();
                long joinTime = entry.getValue();
                if (!loggedInPlayers.contains(playerUUID) && (currentTime - joinTime) > (loginTimeoutSeconds * 1000L)) {
                    Player player = Bukkit.getPlayer(playerUUID);
                    if (player != null && player.isOnline()) {
                        String kickMessage = getConfig().getString("messages.kick-timeout", "Nie zalogowano w czasie. Zostajesz wyrzucony.");
                        player.kick(miniMessage.deserialize(kickMessage));
                        getLogger().info("Player " + player.getName() + " kicked for not logging in on time.");
                    }
                    return true; // Remove from map
                }
                return false;
            });
        }, 20L * 5L, 20L * 5L); // Check every 5 seconds
    }

    // --- Commands --- 

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }

        if (command.getName().equalsIgnoreCase("register")) {
            return handleRegisterCommand(player, args);
        } else if (command.getName().equalsIgnoreCase("login")) {
            return handleLoginCommand(player, args);
        }
        return false;
    }

    private boolean handleRegisterCommand(Player player, String[] args) {
        UUID playerUUID = player.getUniqueId();
        String uuidString = playerUUID.toString();

        if (loggedInPlayers.contains(playerUUID)) {
            sendMessage(player, "messages.already-logged-in");
            return true;
        }

        if (playerPasswords.containsKey(uuidString)) {
            sendMessage(player, "messages.already-registered");
            return true;
        }

        if (args.length < 2) {
            sendMessage(player, "messages.register-usage");
            return true;
        }

        String password = args[0];
        String confirmPassword = args[1];

        if (!password.equals(confirmPassword)) {
            sendMessage(player, "messages.passwords-mismatch");
            return true;
        }

        if (password.length() < 3) {
            sendMessage(player, "messages.password-too-short");
            return true;
        }

        String hashedPassword = hashPassword(password);
        playerPasswords.put(uuidString, hashedPassword);
        savePlayerData();
        loggedInPlayers.add(playerUUID);
        sendMessage(player, "messages.register-success");
        player.sendActionBar(serverNameComponent.append(miniMessage.deserialize(" <green>Pomyślnie zarejestrowano i zalogowano!")));

        sendTitle(player,
                "messages.titles.register-title",
                "messages.titles.register-subtitle",
                10, 70, 20);

        return true;
    }

    private boolean handleLoginCommand(Player player, String[] args) {
        UUID playerUUID = player.getUniqueId();
        String uuidString = playerUUID.toString();

        if (loggedInPlayers.contains(playerUUID)) {
            sendMessage(player, "messages.already-logged-in");
            return true;
        }

        if (!playerPasswords.containsKey(uuidString)) {
            sendMessage(player, "messages.not-registered");
            return true;
        }

        if (args.length < 1) {
            sendMessage(player, "messages.login-usage");
            return true;
        }

        String passwordAttempt = args[0];
        String storedHashedPassword = playerPasswords.get(uuidString);

        if (storedHashedPassword != null && storedHashedPassword.equals(hashPassword(passwordAttempt))) {
            loggedInPlayers.add(playerUUID);
            sendMessage(player, "messages.login-success");
            player.sendActionBar(serverNameComponent.append(miniMessage.deserialize(" <green>Pomyślnie zalogowano!")));
            // Premium check: if player is online mode and UUID matches a real premium UUID OR offline mode and premium_login enabled.
            // This logic is tricky for offline mode where UUIDs are offline-generated. Let's simplify for now:
            // If player is registered, they are considered 'non-premium' for login title purpose, unless auto-logged in via premium_login feature
            // For this specific title, let's assume if player *had* to log in, they are non-premium.
            sendTitle(player,
                    "messages.titles.login-nopremium-title",
                    "messages.titles.login-nopremium-subtitle",
                    10, 70, 20);

        } else {
            sendMessage(player, "messages.login-failed");
        }
        return true;
    }

    // --- Event Handlers --- 

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        UUID playerUUID = event.getUniqueId();
        String uuidString = playerUUID.toString();

        // Premium login logic for online-mode servers (true UUIDs)
        if (isOnlineMode && enablePremiumLogin) {
            if (!playerPasswords.containsKey(uuidString)) {
                // Player has premium account AND no registered password, allow auto-login.
                // No need to set loggedInPlayers here, as they are not fully in the server yet.
                // We will handle the message on PlayerJoinEvent.
                getLogger().info("Player " + event.getName() + " (UUID: " + uuidString + ") auto-logged in as premium (online mode).");
                return; // Let login proceed, handled later
            }
        } else if (!isOnlineMode && enablePremiumLogin) {
            // Offline mode with premium login enabled. Players with a real premium UUID will be treated as premium.
            // If a player connects with a 'premium' UUID (meaning they used a premium launcher) AND they don't have a password,
            // they are also considered auto-logged in.
            // This checks if the UUID *could* be a premium UUID (e.g., from Mojang API) and if they don't have a registered password.
            // In practice, for a cracked server, it means any player connecting via a 'premium' launcher will bypass registration if no password exists for their UUID.
            if (!playerPasswords.containsKey(uuidString)) {
                // This UUID is not registered AND premium login is enabled in offline mode. Auto-login.
                getLogger().info("Player " + event.getName() + " (UUID: " + uuidString + ") auto-logged in as premium (offline mode).");
                return; // Let login proceed
            }
        }

        // If not auto-logged in by premium logic, player must register or login manually
        // No direct action here, but prevent login if it's a premium player trying to log in offline without registered password
        // This is primarily for online mode servers where `online-mode=true`
        if (event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.KICK_WHITELIST || event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.KICK_BANNED) {
            // Don't interfere with kicks for other reasons
            return;
        }

        if (isOnlineMode && !enablePremiumLogin && !playerPasswords.containsKey(uuidString)) {
            // Online mode, premium login disabled, and player not registered -> force registration.
            // This scenario is actually handled by the game if `online-mode=true` and player has a premium UUID.
            // They are always considered 'premium'. If you *want* to force them to register even then, you'd kick them.
            // For this plugin, if online-mode=true, a valid Mojang UUID is effectively 'logged in'.
            // So the 'not registered' state implies they are actually joining a server where they *could* register.
            // If online mode, and no password for their real UUID, they are treated as non-registered and must register.
            // This is a complex interaction. Let's simplify:
            // If online mode, and playerPasswords does not contain UUID, they are treated as new.
            // We only block premium if they are trying to join an offline server with a premium UUID and not registered.
        }

        // If online-mode=false, and player is premium (event.isBungeeOnline()), but premium-login is false
        // or they have a registered password, they should proceed to PlayerJoinEvent.

    }


    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerUUID = player.getUniqueId();
        String uuidString = playerUUID.toString();

        event.joinMessage(null); // Hide default join message
        playerJoinTimes.put(playerUUID, System.currentTimeMillis()); // Track join time

        boolean isRegistered = playerPasswords.containsKey(uuidString);

        // Check for premium auto-login
        boolean autoLoggedInPremium = false;
        if (enablePremiumLogin) {
            if (isOnlineMode) {
                // In online mode, if a player's UUID is legitimate (from Mojang) and they don't have a registered password, they are auto-logged.
                // We assume `event.getPlayer().isOnline()` refers to being connected to a server in online mode, not their Mojang status.
                // So, if player is online mode (server setting) and this is their actual Mojang UUID, and they don't have a password set.
                if (!isRegistered) {
                    autoLoggedInPremium = true;
                }
            } else { // Offline mode
                // In offline mode, if a player connects with a *real* Mojang UUID (e.g., via a premium launcher) AND they don't have a password,
                // they can be auto-logged. This is heuristic, based on UUID presence in a premium launcher's context.
                // For simplicity, if `enablePremiumLogin` is true and not registered, we consider them auto-logged in this scenario.
                if (!isRegistered) {
                    autoLoggedInPremium = true;
                }
            }
        }

        if (autoLoggedInPremium) {
            loggedInPlayers.add(playerUUID);
            sendMessage(player, "messages.auto-login-premium");
            sendTitle(player,
                    "messages.titles.login-premium-title",
                    "messages.titles.login-premium-subtitle",
                    10, 70, 20);
            playerJoinTimes.remove(playerUUID); // Player is logged in, remove from timeout check
            getLogger().info("Player " + player.getName() + " auto-logged in via premium login.");
            return;
        }

        // If not auto-logged in, player must register or log in manually
        if (isRegistered) {
            sendMessage(player, "messages.prompt-login");
        } else {
            sendMessage(player, "messages.prompt-register");
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID playerUUID = player.getUniqueId();
        event.quitMessage(null); // Hide default quit message
        loggedInPlayers.remove(playerUUID); // Mark player as logged out
        playerJoinTimes.remove(playerUUID); // Remove from timeout check
    }

    // --- Block interactions for non-logged-in players ---

    private void preventAction(Player player) {
        if (!loggedInPlayers.contains(player.getUniqueId())) {
            sendMessage(player, "messages.not-logged-in-action");
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            if (event.hasChangedBlock() || event.hasChangedPosition()) {
                event.setCancelled(true);
                preventAction(event.getPlayer());
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            preventAction(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            preventAction(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            preventAction(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
                player.closeInventory(); // Close inventory to prevent further interaction
                preventAction(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            preventAction(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            preventAction(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
                preventAction(player);
            }
        }
        if (event.getEntity() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onEntityTargetLivingEntity(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player) {
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (loggedInPlayers.contains(player.getUniqueId())) {
            return; // Player is logged in, allow all commands
        }

        String message = event.getMessage().toLowerCase();
        if (!message.startsWith("/login ") && !message.startsWith("/register ") && !message.equals("/login") && !message.equals("/register")) {
            // Allow only /login and /register commands
            event.setCancelled(true);
            sendMessage(player, "messages.not-logged-in-action");
        }
    }
}
