package com.hypecode.logowanie;

import com.google.common.hash.Hashing;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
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
import java.util.Arrays;
import java.util.HashSet;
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
    // .systemMessage() i .postProcessor(text -> text.replace() - to jest tylko komentarz, nie kod
    private MiniMessage miniMessage;

    @Override
    public void onEnable() {
        // Sprawdzenie trybu online serwera
        this.isOnlineMode = Bukkit.getServer().getOnlineMode();

        // Inicjalizacja MiniMessage
        // Dodano postProcessor do obsługi legacy kodów '&' przed parsowaniem MiniMessage
        this.miniMessage = MiniMessage.builder()
                .postProcessor(text -> Component.text(text.replace('&', '§')))
                .build();

        // Save default config if not exists
        saveDefaultConfig();

        // Load configuration
        reloadConfigCustom();

        // Register events
        getServer().getPluginManager().registerEvents(this, this);

        // Register commands
        Objects.requireNonNull(getCommand("register")).setExecutor(this);
        Objects.requireNonNull(getCommand("login")).setExecutor(this);

        // Start login timeout task
        startLoginTimeoutTask();

        getLogger().info("HypecodeLogowanie has been enabled!");
    }

    @Override
    public void onDisable() {
        savePlayerData();
        if (loginTimeoutTask != null) {
            loginTimeoutTask.cancel();
        }
        getLogger().info("HypecodeLogowanie has been disabled!");
    }

    private void reloadConfigCustom() {
        reloadConfig(); // Reloads the plugin's default config.yml
        this.serverNameComponent = parseMessage(getConfig().getString("messages.server-name", "&D&lHYPE&F&lCODE"));
        this.loginTimeoutSeconds = getConfig().getLong("settings.login-timeout-seconds", 120);
        this.enablePremiumLogin = getConfig().getBoolean("settings.enable-premium-login", true);

        // Load player data
        dataFile = new File(getDataFolder(), "playerdata.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Could not create playerdata.yml! " + e.getMessage());
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        if (dataConfig.isConfigurationSection("passwords")) {
            for (String key : dataConfig.getConfigurationSection("passwords").getKeys(false)) {
                playerPasswords.put(key, dataConfig.getString("passwords." + key));
            }
        }
        getLogger().info("Loaded " + playerPasswords.size() + " player passwords.");
    }

    private void savePlayerData() {
        dataConfig.set("passwords", null); // Clear existing passwords to write fresh
        for (Map.Entry<String, String> entry : playerPasswords.entrySet()) {
            dataConfig.set("passwords." + entry.getKey(), entry.getValue());
        }
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            getLogger().severe("Could not save playerdata.yml! " + e.getMessage());
        }
    }

    private Component getPrefixedMessage(String path) {
        return serverNameComponent.append(parseMessage(getConfig().getString(path, "")));
    }

    private Component parseMessage(String message) {
        if (message == null || message.isEmpty()) {
            return Component.empty();
        }
        // Convert '&' codes to '§' before MiniMessage parsing.
        // MiniMessage has its own color codes, but some users might still use '&'.
        String processedMessage = message.replace('&', '§');
        return miniMessage.deserialize(processedMessage);
    }

    private String hashPassword(String password) {
        // Using SHA-256 for password hashing
        return Hashing.sha256()
                .hashString(password, StandardCharsets.UTF_8)
                .toString();
    }

    private void startLoginTimeoutTask() {
        // Cancel any existing task to avoid duplicates
        if (loginTimeoutTask != null) {
            loginTimeoutTask.cancel();
        }
        loginTimeoutTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            long currentTime = System.currentTimeMillis();
            playerJoinTimes.forEach((uuid, joinTime) -> {
                if (!loggedInPlayers.contains(uuid) && (currentTime - joinTime) > (loginTimeoutSeconds * 1000)) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player != null) {
                        player.kick(getPrefixedMessage("messages.kick-timeout"));
                        playerJoinTimes.remove(uuid); // Remove after kick
                    }
                }
            });
        }, 0L, 20L * 5); // Check every 5 seconds
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Tylko gracze mogą używać tej komendy."));
            return true;
        }

        String playerNameUUID = player.getUniqueId().toString();

        if (command.getName().equalsIgnoreCase("register")) {
            if (loggedInPlayers.contains(player.getUniqueId())) {
                player.sendMessage(getPrefixedMessage("messages.already-logged-in"));
                return true;
            }
            if (playerPasswords.containsKey(playerNameUUID)) {
                player.sendMessage(getPrefixedMessage("messages.already-registered"));
                return true;
            }
            if (args.length < 2) {
                player.sendMessage(getPrefixedMessage("messages.register-usage"));
                return true;
            }
            String password = args[0];
            String confirmPassword = args[1];

            if (!password.equals(confirmPassword)) {
                player.sendMessage(getPrefixedMessage("messages.passwords-mismatch"));
                return true;
            }
            if (password.length() < 3) {
                player.sendMessage(getPrefixedMessage("messages.password-too-short"));
                return true;
            }

            playerPasswords.put(playerNameUUID, hashPassword(password));
            loggedInPlayers.add(player.getUniqueId());
            savePlayerData();
            player.sendMessage(getPrefixedMessage("messages.register-success"));
            player.sendTitle(createTitle("register-title", "register-subtitle"));
            return true;

        } else if (command.getName().equalsIgnoreCase("login")) {
            if (loggedInPlayers.contains(player.getUniqueId())) {
                player.sendMessage(getPrefixedMessage("messages.already-logged-in"));
                return true;
            }
            if (!playerPasswords.containsKey(playerNameUUID)) {
                player.sendMessage(getPrefixedMessage("messages.not-registered"));
                return true;
            }
            if (args.length < 1) {
                player.sendMessage(getPrefixedMessage("messages.login-usage"));
                return true;
            }
            String password = args[0];

            if (playerPasswords.get(playerNameUUID).equals(hashPassword(password))) {
                loggedInPlayers.add(player.getUniqueId());
                player.sendMessage(getPrefixedMessage("messages.login-success"));
                // Determine if it's a premium login for title (might need more sophisticated check)
                Title loginTitle = createTitle("login-nopremium-title", "login-nopremium-subtitle");
                if (isOnlineMode && player.isOnline() && player.isWhitelisted()) { // Simple proxy for premium in online mode
                     // More robust check for premium account could be done here if needed.
                     // For now, assuming if online mode and player is 'whitelisted' (not true premium check but a placeholder)
                    loginTitle = createTitle("login-premium-title", "login-premium-subtitle");
                }
                player.sendTitle(loginTitle);
                return true;
            } else {
                player.sendMessage(getPrefixedMessage("messages.login-failed"));
                return true;
            }
        }

        return false;
    }

    private Title createTitle(String titlePath, String subtitlePath) {
        String titleStr = getConfig().getString("messages.titles." + titlePath, "");
        String subtitleStr = getConfig().getString("messages.titles." + subtitlePath, "");
        Component title = parseMessage(titleStr);
        Component subtitle = parseMessage(subtitleStr);

        return Title.title(title, subtitle, Times.times(Duration.ofMillis(500), Duration.ofMillis(3000), Duration.ofMillis(1000)));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        // This event runs asynchronously before the player fully joins.
        // It's used to check premium status before the player is added to the server's player list.

        UUID playerUUID = event.getUniqueId();
        String playerNameUUID = playerUUID.toString();

        // If premium login is enabled and the server is in online mode, check for automatic login
        if (isOnlineMode && enablePremiumLogin) {
            // If the player has a password registered, they must log in manually, even if premium.
            if (playerPasswords.containsKey(playerNameUUID)) {
                // The player must still login manually with /login.
                // We don't block them here, but the PlayerJoinEvent will handle the login prompt.
                return;
            }
            // If no password registered, and it's an online mode server with premium login enabled,
            // the player is automatically logged in as premium.
            // No need to set loggedInPlayers here, it's handled in PlayerJoinEvent because that's synchronous.
            // We just let them through and mark them for premium auto-login later.
            // For now, no action needed here, just allow them to connect.
            return;
        }

        // If premium login is enabled but server is offline mode
        if (!isOnlineMode && enablePremiumLogin) {
            // In offline mode, if a player tries to join with a UUID that would map to a premium account
            // but already has a password registered, they must still use /login. (Not auto-login for them)
            if (playerPasswords.containsKey(playerNameUUID)) {
                return; // Let PlayerJoinEvent handle the prompt.
            }

            // If no password registered, and it's an offline mode server with premium login enabled,
            // and the player's UUID matches a real premium UUID (meaning they joined via premium launcher).
            // This check is tricky. event.isOnlineMode() here checks if THIS specific player is connecting as an online-mode player.
            // If a player connects with a real UUID in an offline-mode server, it implies a premium launcher.
            if (event.isOnlineMode()) { // This means the client is connecting in online-mode fashion
                // Auto-login as premium if no password is set.
                // Again, just let them through, PlayerJoinEvent will handle the actual login state.
                return;
            } else {
                // If they are not online-mode connecting AND have no password, then they're a non-premium player.
                // In this specific scenario, if enablePremiumLogin is true, it generally means
                // we want premium players to be able to auto-login. If an offline player tries to join
                // without a password AND not connecting as premium, they should be prompted to register.
                // This block specifically for `premium-kick` message seems to indicate a check was intended
                // for offline players trying to leverage premium auto-login without actually being premium.
                // However, the current logic is to allow them and then manage it in PlayerJoinEvent.
                // Let's refine this to kick if they claim premium without actual premium login in offline mode.

                // If a player connects in offline mode, but `enablePremiumLogin` is true, and they *don't* have a password,
                // and they are *not* connecting as an online-mode client (event.isOnlineMode() is false),
                // then they are essentially a cracked client on an offline server trying to get premium benefits without registration.
                // We should ensure they register.
                // The original config message `premium-kick` seems to imply a different scenario.
                // For now, we'll let PlayerJoinEvent handle the prompt to register for offline players without password.
            }
        }
        // If neither online-mode premium auto-login nor specific offline-mode premium auto-login applies,
        // or if premium login is disabled, then the player MUST register/login.
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerUUID = player.getUniqueId();
        String playerNameUUID = playerUUID.toString();

        playerJoinTimes.put(playerUUID, System.currentTimeMillis());

        // Clear any previous title before sending new ones
        player.hideTitle();

        // Check for premium auto-login scenarios first
        if (enablePremiumLogin) {
            if (isOnlineMode) {
                // Online mode server: if player has no registered password, they auto-login as premium.
                if (!playerPasswords.containsKey(playerNameUUID)) {
                    loggedInPlayers.add(playerUUID);
                    player.sendMessage(getPrefixedMessage("messages.auto-login-premium"));
                    player.sendTitle(createTitle("login-premium-title", "login-premium-subtitle"));
                    playerJoinTimes.remove(playerUUID);
                    return; // Player is logged in, no further action needed.
                }
            } else { // Offline mode server
                // If player has a registered password, they must use /login.
                if (playerPasswords.containsKey(playerNameUUID)) {
                    // Fall through to registration/login prompt below.
                } else {
                    // In offline-mode with enablePremiumLogin, if no password is set, we check if they are connecting 'as premium'.
                    // This is usually inferred by their client providing a 'real' UUID, but Bukkit's getUniqueId()
                    // in offline mode generates an offline UUID. The `isOnlineMode()` check on AsyncPlayerPreLoginEvent is more reliable.
                    // Since we can't easily check 'premium' status here in PlayerJoinEvent in offline mode,
                    // we'll assume if they DON'T have a password, they should register, UNLESS they are connecting with a premium client (not easily verifiable here).
                    // For simplicity, in offline mode, if no password, they MUST register.
                    // The `premium-kick` message suggests a scenario where an offline player tries to bypass this.
                    // For now, let's treat offline players without password as requiring registration.
                    // If a premium player joins an offline server and doesn't have a password, they still need to register.
                }
            }
        }

        // If not already logged in by premium auto-login, handle normal login/registration flow
        if (!loggedInPlayers.contains(playerUUID)) {
            player.setInvulnerable(true); // Prevent damage until logged in
            player.setAllowFlight(true); // Allow flight if creative/spectator, but freeze movement
            player.setFlying(true); // Freeze player

            if (playerPasswords.containsKey(playerNameUUID)) {
                player.sendMessage(getPrefixedMessage("messages.prompt-login"));
            } else {
                player.sendMessage(getPrefixedMessage("messages.prompt-register"));
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerUUID = event.getPlayer().getUniqueId();
        loggedInPlayers.remove(playerUUID);
        playerJoinTimes.remove(playerUUID);
        event.getPlayer().setInvulnerable(false); // Ensure invulnerability is reset
        event.getPlayer().setFlying(false);
        event.getPlayer().setAllowFlight(false);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            // Prevent any movement before login, but allow camera movement.
            if (event.getFrom().getX() != event.getTo().getX() ||
                event.getFrom().getY() != event.getTo().getY() ||
                event.getFrom().getZ() != event.getTo().getZ()) {
                event.setCancelled(true);
            }
            // Teleport back to original position if they moved
            if (!event.isCancelled()) { // If not cancelled by explicit move, might be camera movement
                if (event.hasChangedBlock() || event.hasChangedPosition()) {
                    event.getPlayer().teleport(event.getFrom());
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            String command = event.getMessage().toLowerCase();
            // Allow only /login and /register commands before logging in
            if (!(command.startsWith("/login ") || command.startsWith("/register "))) {
                event.setCancelled(true);
                event.getPlayer().sendMessage(getPrefixedMessage("messages.not-logged-in-action"));
            }
        }
    }

    // Prevent various actions before login
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(getPrefixedMessage("messages.not-logged-in-action"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(getPrefixedMessage("messages.not-logged-in-action"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(getPrefixedMessage("messages.not-logged-in-action"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage(getPrefixedMessage("messages.not-logged-in-action"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(getPrefixedMessage("messages.not-logged-in-action"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(getPrefixedMessage("messages.not-logged-in-action"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
            // No message here, as it can be spammy.
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player damager && !loggedInPlayers.contains(damager.getUniqueId())) {
            event.setCancelled(true);
            damager.sendMessage(getPrefixedMessage("messages.not-logged-in-action"));
        }
        if (event.getEntity() instanceof Player damaged && !loggedInPlayers.contains(damaged.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityTargetLivingEntity(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && !loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

}
