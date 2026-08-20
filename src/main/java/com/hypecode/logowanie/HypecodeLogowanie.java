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
        isOnlineMode = Bukkit.getServer().getOnlineMode(); // Check server's online-mode setting

        // Load premium player names for offline mode if enabled
        List<String> configuredPremiumPlayers = getConfig().getStringList("settings.premium-players");
        premiumPlayerNames = configuredPremiumPlayers.stream()
                .map(String::toLowerCase)
                .collect(Collectors.toSet());

        // Initialize data file
        dataFile = new File(getDataFolder(), "playerdata.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Nie można utworzyć pliku playerdata.yml: " + e.getMessage());
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        loadPlayerData();

        // Register events
        getServer().getPluginManager().registerEvents(this, this);

        // Register commands
        Objects.requireNonNull(getCommand("register")).setExecutor(this);
        Objects.requireNonNull(getCommand("login")).setExecutor(this);

        getLogger().info(formatMessage("&aHypecodeLogowanie zostało włączone!"));
    }

    @Override
    public void onDisable() {
        savePlayerData();
        getLogger().info(formatMessage("&cHypecodeLogowanie zostało wyłączone!"));
    }

    private void loadPlayerData() {
        for (String key : dataConfig.getKeys(false)) {
            // Player data can be stored by UUID (online mode) or player name (offline mode non-premium)
            playerPasswords.put(key, dataConfig.getString(key));
        }
        getLogger().info(String.format("Załadowano %d danych graczy.", playerPasswords.size()));
    }

    private void savePlayerData() {
        for (Map.Entry<String, String> entry : playerPasswords.entrySet()) {
            dataConfig.set(entry.getKey(), entry.getValue());
        }
        try {
            dataConfig.save(dataFile);
            getLogger().info(String.format("Zapisano %d danych graczy.", playerPasswords.size()));
        } catch (IOException e) {
            getLogger().severe("Nie można zapisać pliku playerdata.yml: " + e.getMessage());
        }
    }

    private String hashPassword(String password) {
        return Hashing.sha256()
                .hashString(password, StandardCharsets.UTF_8)
                .toString();
    }

    private Component formatMessage(String message) {
        return miniMessage.deserialize(message.replace("&", "§"))
                .insert("<hover:show_text:'<gray>HypecodeLogowanie</gray>'>[" + serverName + "]</hover> ", 0);
    }

    private void sendTitle(Player player, String mainTitle, String subTitle) {
        Title title = Title.title(
                miniMessage.deserialize(mainTitle.replace("&", "§")),
                miniMessage.deserialize(subTitle.replace("&", "§")),
                Times.times(Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofMillis(1000))
        );
        player.showTitle(title);
    }

    @EventHandler
    public void onAsyncPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        UUID playerUUID = event.getUniqueId();
        String playerName = event.getName();
        String playerIdentifier = isOnlineMode ? playerUUID.toString() : playerName.toLowerCase();

        // Check if player is premium for automatic login
        boolean isPremium = event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED;
        boolean isConfiguredPremium = premiumPlayerNames.contains(playerName.toLowerCase());

        // Handle premium login scenarios
        if (enablePremiumLogin && isPremium) {
            // Player is premium and server is online mode, or configured as premium in offline mode
            // If they are registered, allow them to bypass login if no password is set for their UUID.
            // If a password is set, they must log in manually.
            if (playerPasswords.containsKey(playerUUID.toString())) {
                // Registered premium player, they still need to login
                loggedInPlayers.remove(playerUUID); // Ensure they are not marked as logged in yet
                return; // Let them connect, but they'll be blocked by PlayerJoinEvent for action
            } else {
                // Premium player not registered, automatically log them in
                loggedInPlayers.add(playerUUID);
                event.setLoginResult(AsyncPlayerPreLoginEvent.Result.ALLOWED);
                event.setKickMessage(Component.empty()); // No kick
                return;
            }
        } else if (enablePremiumLogin && isConfiguredPremium && !isOnlineMode) {
            // This case handles a player trying to use a 'premium' username in offline mode
            // We should kick them if they are in the configured premium list but server is offline mode.
            event.setLoginResult(AsyncPlayerPreLoginEvent.Result.KICK_OTHER);
            event.setKickMessage(formatMessage(premiumKickMessage));
            return;
        }


        // For non-premium players or premium players who registered a password
        if (playerPasswords.containsKey(playerIdentifier)) {
            // Player is registered, they need to log in
            loggedInPlayers.remove(playerUUID); // Ensure not logged in
        } else {
            // Player is not registered, they need to register
            loggedInPlayers.remove(playerUUID); // Ensure not logged in
        }
        event.setLoginResult(AsyncPlayerPreLoginEvent.Result.ALLOWED);
        event.setKickMessage(Component.empty()); // No kick
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerUUID = player.getUniqueId();
        String playerName = player.getName();
        String playerIdentifier = isOnlineMode ? playerUUID.toString() : playerName.toLowerCase();

        event.joinMessage(null); // Suppress default join message

        playerJoinTimes.put(playerUUID, System.currentTimeMillis());

        if (loggedInPlayers.contains(playerUUID)) {
            // Player was automatically logged in (premium without password)
            player.sendMessage(formatMessage(loginTitlePremium + " " + loginSubtitlePremium)); // Send a quick message
            sendTitle(player, loginTitlePremium, loginSubtitlePremium);
            return;
        }

        // Send login/register message
        if (playerPasswords.containsKey(playerIdentifier)) {
            player.sendMessage(formatMessage("&eWitaj &b" + player.getName() + "&e! Aby zagrać, wpisz &a/login <hasło>&e."));
        } else {
            player.sendMessage(formatMessage("&eWitaj &b" + player.getName() + "&e! Zarejestruj się, wpisując &a/register <hasło> <powtórz_hasło>&e."));
        }

        // Schedule kick task if player doesn't log in/register
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline() && !loggedInPlayers.contains(playerUUID)) {
                player.kick(formatMessage("&cZbyt długo czekałeś na zalogowanie/rejestrację!"));
            }
        }, loginTimeoutSeconds * 20L); // Convert seconds to ticks

        // Remove the player from the map after the timeout to prevent memory leaks if they don't get kicked for some reason
        Bukkit.getScheduler().runTaskLater(this, () -> {
            playerJoinTimes.remove(playerUUID);
        }, loginTimeoutSeconds * 20L + 100L); // A bit after potential kick
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        event.quitMessage(null); // Suppress default quit message
        loggedInPlayers.remove(event.getPlayer().getUniqueId());
        playerJoinTimes.remove(event.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(formatMessage("&cTylko gracze mogą używać tej komendy."));
            return true;
        }

        UUID playerUUID = player.getUniqueId();
        String playerIdentifier = isOnlineMode ? playerUUID.toString() : player.getName().toLowerCase();

        if (command.getName().equalsIgnoreCase("register")) {
            if (loggedInPlayers.contains(playerUUID)) {
                player.sendMessage(formatMessage("&cNie możesz się zarejestrować, jesteś już zalogowany!"));
                return true;
            }
            if (playerPasswords.containsKey(playerIdentifier)) {
                player.sendMessage(formatMessage("&cMasz już zarejestrowane konto. Zaloguj się używając /login <hasło>."));
                return true;
            }
            if (args.length != 2) {
                player.sendMessage(formatMessage("&cPrawidłowe użycie: /register <hasło> <powtórz_hasło>"));
                return true;
            }

            String password = args[0];
            String confirmPassword = args[1];

            if (!password.equals(confirmPassword)) {
                player.sendMessage(formatMessage("&cHasła nie pasują do siebie!"));
                return true;
            }
            if (password.length() < 6) { // Minimum password length
                player.sendMessage(formatMessage("&cHasło musi mieć co najmniej 6 znaków."));
                return true;
            }

            playerPasswords.put(playerIdentifier, hashPassword(password));
            loggedInPlayers.add(playerUUID);
            savePlayerData();
            player.sendMessage(formatMessage("&aPomyślnie zarejestrowano! Witaj na serwerze!"));
            sendTitle(player, registerTitle, registerSubtitle);
            return true;

        } else if (command.getName().equalsIgnoreCase("login")) {
            if (loggedInPlayers.contains(playerUUID)) {
                player.sendMessage(formatMessage("&cJesteś już zalogowany!"));
                return true;
            }
            if (!playerPasswords.containsKey(playerIdentifier)) {
                player.sendMessage(formatMessage("&cNie masz zarejestrowanego konta. Zarejestruj się używając /register <hasło> <powtórz_hasło>."));
                return true;
            }
            if (args.length != 1) {
                player.sendMessage(formatMessage("&cPrawidłowe użycie: /login <hasło>"));
                return true;
            }

            String password = args[0];
            String storedPasswordHash = playerPasswords.get(playerIdentifier);

            if (hashPassword(password).equals(storedPasswordHash)) {
                loggedInPlayers.add(playerUUID);
                player.sendMessage(formatMessage("&aPomyślnie zalogowano! Witaj na serwerze!"));
                // Check if the player is premium based on if their UUID was used to store their password
                boolean isPremiumLogin = isOnlineMode && playerPasswords.containsKey(playerUUID.toString());
                if (isPremiumLogin) {
                    sendTitle(player, loginTitlePremium, loginSubtitlePremium);
                } else {
                    sendTitle(player, loginTitleNoPremium, loginSubtitleNoPremium);
                }
            } else {
                player.sendMessage(formatMessage("&cNieprawidłowe hasło!"));
            }
            return true;
        }
        return false;
    }

    // --- Events to block actions for non-logged-in players ---

    private boolean isNotLoggedIn(Player player) {
        if (!loggedInPlayers.contains(player.getUniqueId())) {
            player.sendMessage(formatMessage("&cNie możesz tego zrobić, dopóki się nie zalogujesz/zarejestrujesz!"));
            return true;
        }
        return false;
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        if (isNotLoggedIn(event.getPlayer())) {
            if (event.hasChangedBlock()) { // Only cancel if the player actually moves to a new block
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (isNotLoggedIn(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        if (isNotLoggedIn(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (isNotLoggedIn(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (isNotLoggedIn(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (isNotLoggedIn(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && isNotLoggedIn(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && isNotLoggedIn(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && isNotLoggedIn(player)) {
            event.setCancelled(true);
        }
        if (event.getEntity() instanceof Player player && isNotLoggedIn(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityTargetLivingEntity(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && isNotLoggedIn(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (loggedInPlayers.contains(player.getUniqueId())) {
            return; // Player is logged in, allow all commands
        }

        String command = event.getMessage().toLowerCase();
        // Allow /login and /register commands
        if (command.startsWith("/login") || command.startsWith("/register")) {
            return;
        }

        // Allow some whitelisted commands, e.g., for help or server info
        List<String> allowedCommands = getConfig().getStringList("settings.allowed-unlogged-commands");
        for (String allowedCmd : allowedCommands) {
            if (command.startsWith("/" + allowedCmd.toLowerCase())) {
                return;
            }
        }

        player.sendMessage(formatMessage("&cNie możesz używać tej komendy, dopóki się nie zalogujesz/zarejestrujesz!"));
        event.setCancelled(true);
    }
}
