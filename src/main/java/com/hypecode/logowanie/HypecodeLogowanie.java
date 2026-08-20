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
    // Premium players will still use their online UUIDs even in offline mode. This is why a separate premiumPlayerNames set is needed.
    private final Map<String, String> playerPasswords = new ConcurrentHashMap<>(); // Key is UUID.toString() or Player.getName()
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
        return miniMessage.deserialize(serverName + " <gray>\\u00BB</gray> " + message);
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

            String key = isOnlineMode ? player.getUniqueId().toString() : player.getName().toLowerCase();
            if (playerPasswords.containsKey(key)) {
                player.sendMessage(getPrefixedMessage("<red>Jesteś już zarejestrowany. Użyj /login."));
                return true;
            }

            playerPasswords.put(key, hashPassword(password));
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
            String key = isOnlineMode ? player.getUniqueId().toString() : player.getName().toLowerCase();

            if (!playerPasswords.containsKey(key)) {
                player.sendMessage(getPrefixedMessage("<red>Nie jesteś zarejestrowany. Użyj /register."));
                return true;
            }

            if (playerPasswords.get(key).equals(hashPassword(password))) {
                loggedInPlayers.add(player.getUniqueId());
                playerJoinTimes.remove(player.getUniqueId()); // Remove from kick queue

                boolean isPremium = isOnlineMode || premiumPlayerNames.contains(player.getName().toLowerCase());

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
        if (!enablePremiumLogin || isOnlineMode) {
            // If premium login is disabled or server is in online mode, let Bukkit handle authentication.
            // Players will be prompted to register/login by our plugin during PlayerJoinEvent if needed.
            return;
        }

        // Server is in offline mode and enablePremiumLogin is true.
        // We need to check if the player should be treated as premium (auto-login).
        String playerNameLower = event.getName().toLowerCase();
        if (premiumPlayerNames.contains(playerNameLower)) {
            // This player is configured as premium in offline mode.
            // Check if they have a registered password under their online UUID (if they ever connected in online mode)
            // or if they registered under their name in offline mode.
            // For offline mode premium, we want them to bypass login if possible.

            // Get their *actual* online UUID, if available, by simulating online-mode UUID calculation.
            // This is a common pattern for offline servers supporting premium, but can be complex.
            // For simplicity and security, we will assume premium players always try to connect with their
            // *online* UUID and if they have a password associated with that UUID, we treat them as
            // a registered premium player. If not, they are kicked for not being able to auto-login.
            UUID onlineUuid = Bukkit.getOfflinePlayer(event.getName()).getUniqueId(); // This gets the UUID that *would* be assigned in online-mode

            // If a premium player has an existing password registered under their *online* UUID,
            // they must still log in manually. We only allow auto-login if they haven't registered.
            if (playerPasswords.containsKey(onlineUuid.toString())) {
                // Player has registered a password, they will need to login manually in PlayerJoinEvent
                // Don't kick them here, let them join.
                return;
            }

            // If no password registered, allow them to join and they will be auto-logged in.
            // We'll mark them as logged in in PlayerJoinEvent.
            // This allows 'premium' players to join without password if enablePremiumLogin is true
            // AND they haven't manually registered a password under their online UUID.
            getLogger().info(event.getName() + " is recognized as a premium player in offline mode. Allowing entry.");
            // No action needed here, will handle auto-login in PlayerJoinEvent
        } else {
            // Non-premium player in offline mode. They *must* register/login.
            // We need to ensure their UUID is consistent. For offline mode, UUIDs are generated based on name.
            // Bukkit automatically generates an offline UUID if online-mode is false.
            // The PlayerJoinEvent will handle login/registration for these players.
        }
    }


    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerUuid = player.getUniqueId();
        String playerNameLower = player.getName().toLowerCase();

        event.joinMessage(null); // Hide default join message

        playerJoinTimes.put(playerUuid, System.currentTimeMillis());

        boolean isPremiumPlayerConfigured = premiumPlayerNames.contains(playerNameLower);
        String registrationKey = isOnlineMode ? playerUuid.toString() : playerNameLower;

        // Auto-login for premium players (if enabled and no password registered)
        if (enablePremiumLogin && (isOnlineMode || isPremiumPlayerConfigured)) {
            // If server is online mode OR it's an offline premium player
            // and they have NOT registered a password, auto-login them.
            if (!playerPasswords.containsKey(registrationKey)) {
                loggedInPlayers.add(playerUuid);
                playerJoinTimes.remove(playerUuid); // Remove from kick queue
                player.sendMessage(getPrefixedMessage("<green>Zostałeś automatycznie zalogowany jako gracz premium!"));
                player.showTitle(Title.title(
                        miniMessage.deserialize(loginTitlePremium),
                        miniMessage.deserialize(loginSubtitlePremium),
                        Times.times(Duration.ofMillis(500), Duration.ofMillis(3000), Duration.ofMillis(500))
                ));
                return; // Player is logged in, no further action needed
            } else if (isOnlineMode) {
                 // Premium player in online mode, but has a registered password.
                 // They must log in manually. No auto-login.
            } else if (isPremiumPlayerConfigured) {
                 // Offline premium player, but has a registered password.
                 // They must log in manually using their OFFLINE mode name as key.
                 // We don't allow them to connect if they have an online-mode UUID password.
                 // This is a complex scenario: If an offline premium player has a password for their *online* UUID,
                 // they *cannot* log in in offline mode, as their UUID is different.
                 // This requires a choice: either force them to register under their offline name, or kick them.
                 // For now, if they are configured as premium and have a password registered for the offline name key,
                 // they must use /login. If they have a password registered for an ONLINE UUID, they simply won't match.
                 // The pre-login check should have handled this.
            }
        }


        // If not auto-logged in, check if they need to register or log in.
        if (!loggedInPlayers.contains(playerUuid)) {
            if (playerPasswords.containsKey(registrationKey)) {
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
