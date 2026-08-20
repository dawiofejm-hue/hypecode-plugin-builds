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

    @Override
    public void onEnable() {
        // Save default config if it doesn't exist
        saveDefaultConfig();

        // Load custom messages and settings
        serverName = getConfig().getString("messages.server-name", "&bSerwer");
        loginTimeoutSeconds = getConfig().getLong("settings.login-timeout-seconds", 120);
        enablePremiumLogin = getConfig().getBoolean("settings.enable-premium-login", false);
        List<String> configuredPremiumPlayers = getConfig().getStringList("settings.premium-players");
        if (configuredPremiumPlayers != null) {
            premiumPlayerNames.addAll(configuredPremiumPlayers.stream().map(String::toLowerCase).collect(Collectors.toSet()));
        }

        // Check server online mode
        isOnlineMode = Bukkit.getServer().getOnlineMode();
        if (!isOnlineMode) {
            getLogger().warning("Serwer działa w trybie OFFLINE. Upewnij się, że opcja enable-premium-login jest poprawnie skonfigurowana.");
        }

        // Initialize data file for player passwords
        dataFile = new File(getDataFolder(), "playerdata.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Nie można utworzyć pliku playerdata.yml: " + e.getMessage());
                Bukkit.getPluginManager().disablePlugin(this);
                return;
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        loadPlayerPasswords();

        // Register events
        getServer().getPluginManager().registerEvents(this, this);

        // Register commands
        Objects.requireNonNull(getCommand("register")).setExecutor(this);
        Objects.requireNonNull(getCommand("login")).setExecutor(this);

        // Start login timeout task
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            long currentTime = System.currentTimeMillis();
            playerJoinTimes.forEach((uuid, joinTime) -> {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && !loggedInPlayers.contains(uuid) && (currentTime - joinTime) / 1000 > loginTimeoutSeconds) {
                    player.kick(getPrefixedMessage("<red>Zostałeś wyrzucony za brak logowania w wyznaczonym czasie!</red>"));
                    playerJoinTimes.remove(uuid); // Remove after kick
                }
            });
        }, 20L, 20L); // Run every second
        getLogger().info("HypecodeLogowanie został pomyślnie włączony na Minecraft " + Bukkit.getBukkitVersion() + "!");
    }

    @Override
    public void onDisable() {
        savePlayerPasswords();
        getLogger().info("HypecodeLogowanie został wyłączony.");
    }

    private void loadPlayerPasswords() {
        if (dataConfig.isConfigurationSection("passwords")) {
            Set<String> keys = Objects.requireNonNull(dataConfig.getConfigurationSection("passwords")).getKeys(false);
            for (String key : keys) {
                playerPasswords.put(key, dataConfig.getString("passwords." + key));
            }
        }
        getLogger().info("Załadowano " + playerPasswords.size() + " kont graczy.");
    }

    private void savePlayerPasswords() {
        for (Map.Entry<String, String> entry : playerPasswords.entrySet()) {
            dataConfig.set("passwords." + entry.getKey(), entry.getValue());
        }
        try {
            dataConfig.save(dataFile);
            getLogger().info("Zapisano " + playerPasswords.size() + " kont graczy.");
        } catch (IOException e) {
            getLogger().severe("Nie można zapisać pliku playerdata.yml: " + e.getMessage());
        }
    }

    private Component getPrefixedMessage(String message) {
        return miniMessage.deserialize(serverName + " <gray>\\u00BB</gray> " + message);
    }

    private String hashPassword(String password) {
        return Hashing.sha256().hashString(password, StandardCharsets.UTF_8).toString();
    }

    private String getPlayerIdentifier(Player player) {
        return isOnlineMode || player.isPremium() ? player.getUniqueId().toString() : player.getName().toLowerCase();
    }

    private String getPlayerIdentifier(UUID uuid, String playerName) {
        // This method is for AsyncPlayerPreLoginEvent where we don't have a Player object yet.
        // We assume that if online-mode is true, or if player is identified as premium, we use UUID.
        // Otherwise, in offline mode, non-premium players use their name.
        if (isOnlineMode) {
            return uuid.toString();
        } else {
            // Offline mode. Check if player name is in premium list.
            if (enablePremiumLogin && premiumPlayerNames.contains(playerName.toLowerCase())) {
                return uuid.toString(); // Treat as premium, use UUID
            }
            return playerName.toLowerCase(); // Not premium in offline mode, use name
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(getPrefixedMessage("<red>Tylko gracze mogą używać tej komendy.</red>"));
            return true;
        }

        UUID playerUUID = player.getUniqueId();
        String playerIdentifier = getPlayerIdentifier(player);

        if (command.getName().equalsIgnoreCase("register")) {
            if (loggedInPlayers.contains(playerUUID)) {
                player.sendMessage(getPrefixedMessage("<yellow>Jesteś już zalogowany.</yellow>"));
                return true;
            }
            if (playerPasswords.containsKey(playerIdentifier)) {
                player.sendMessage(getPrefixedMessage("<yellow>Masz już zarejestrowane konto. Zaloguj się używając /login <hasło>.</yellow>"));
                return true;
            }
            if (args.length != 2) {
                player.sendMessage(getPrefixedMessage(Objects.requireNonNull(command.getUsage()).replace("<command>", label)));
                return true;
            }
            String password = args[0];
            String confirmPassword = args[1];

            if (password.length() < 6) {
                player.sendMessage(getPrefixedMessage("<red>Hasło musi mieć co najmniej 6 znaków.</red>"));
                return true;
            }
            if (!password.equals(confirmPassword)) {
                player.sendMessage(getPrefixedMessage("<red>Hasła nie są takie same.</red>"));
                return true;
            }

            playerPasswords.put(playerIdentifier, hashPassword(password));
            savePlayerPasswords();
            loggedInPlayers.add(playerUUID);
            player.sendMessage(getPrefixedMessage("<green>Zarejestrowano pomyślnie! Zostałeś automatycznie zalogowany.</green>"));
            player.showTitle(Title.title(miniMessage.deserialize("<green>Zarejestrowano!</green>"), miniMessage.deserialize("<gray>Witamy na serwerze!</gray>"), Times.times(Duration.ofMillis(500), Duration.ofSeconds(2), Duration.ofMillis(500))));
            return true;
        } else if (command.getName().equalsIgnoreCase("login")) {
            if (loggedInPlayers.contains(playerUUID)) {
                player.sendMessage(getPrefixedMessage("<yellow>Jesteś już zalogowany.</yellow>"));
                return true;
            }
            if (!playerPasswords.containsKey(playerIdentifier)) {
                player.sendMessage(getPrefixedMessage("<yellow>Nie masz zarejestrowanego konta. Użyj /register <hasło> <powtórz_hasło>.</yellow>"));
                return true;
            }
            if (args.length != 1) {
                player.sendMessage(getPrefixedMessage(Objects.requireNonNull(command.getUsage()).replace("<command>", label)));
                return true;
            }
            String password = args[0];

            if (playerPasswords.get(playerIdentifier).equals(hashPassword(password))) {
                loggedInPlayers.add(playerUUID);
                player.sendMessage(getPrefixedMessage("<green>Zalogowano pomyślnie!</green>"));
                player.showTitle(Title.title(miniMessage.deserialize("<green>Zalogowano!</green>"), miniMessage.deserialize("<gray>Witamy z powrotem!</gray>"), Times.times(Duration.ofMillis(500), Duration.ofSeconds(2), Duration.ofMillis(500))));
            } else {
                player.sendMessage(getPrefixedMessage("<red>Nieprawidłowe hasło!</red>"));
            }
            return true;
        }
        return false;
    }

    @EventHandler
    public void onAsyncPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        UUID uuid = event.getUniqueId();
        String playerName = event.getName();
        String playerIdentifier = getPlayerIdentifier(uuid, playerName);

        if (enablePremiumLogin && !playerPasswords.containsKey(playerIdentifier)) {
            // Check if player is premium and has no password registered (either by UUID or name)
            // If server is online-mode, all players come with UUID.
            // If server is offline-mode, we check the premiumPlayerNames list.
            if (isOnlineMode || (premiumPlayerNames.contains(playerName.toLowerCase()))) {
                loggedInPlayers.add(uuid); // Automatically log in premium players without a password
                getLogger().info(playerName + " (" + uuid + ") automatycznie zalogowany jako gracz premium.");
            }
        }
    }


    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerUUID = player.getUniqueId();

        playerJoinTimes.put(playerUUID, System.currentTimeMillis());

        if (!loggedInPlayers.contains(playerUUID)) {
            String playerIdentifier = getPlayerIdentifier(player);
            if (playerPasswords.containsKey(playerIdentifier)) {
                player.sendMessage(getPrefixedMessage("<gold>Witaj!</gold> <yellow>Proszę zaloguj się używając /login <hasło>.</yellow>"));
            } else {
                player.sendMessage(getPrefixedMessage("<gold>Witaj!</gold> <yellow>Proszę zarejestruj się używając /register <hasło> <powtórz_hasło>.</yellow>"));
            }
            player.showTitle(Title.title(miniMessage.deserialize("<red>Zaloguj się!</red>"), miniMessage.deserialize("<gray>Użyj /login lub /register</gray>"), Times.times(Duration.ofMillis(500), Duration.ofSeconds(20), Duration.ofMillis(500))));
        } else {
            player.sendMessage(getPrefixedMessage("<green>Witaj z powrotem!</green>"));
            player.showTitle(Title.title(miniMessage.deserialize("<green>Witaj z powrotem!</green>"), miniMessage.deserialize("<gray>Jesteś zalogowany!</gray>"), Times.times(Duration.ofMillis(500), Duration.ofSeconds(2), Duration.ofMillis(500))));
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerUUID = event.getPlayer().getUniqueId();
        loggedInPlayers.remove(playerUUID);
        playerJoinTimes.remove(playerUUID);
    }

    private void checkLoginStatus(Player player, PlayerMoveEvent event) {
        if (player.hasPermission("hypecodelogowanie.bypass")) {
            loggedInPlayers.add(player.getUniqueId()); // Log them in silently if they have bypass
            return;
        }
        if (!loggedInPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendActionBar(getPrefixedMessage("<red>Musisz się zalogować, aby to zrobić! Użyj /login lub /register</red>"));
        }
    }

    private void checkLoginStatus(Player player) {
        if (player.hasPermission("hypecodelogowanie.bypass")) {
            loggedInPlayers.add(player.getUniqueId()); // Log them in silently if they have bypass
            return;
        }
        if (!loggedInPlayers.contains(player.getUniqueId())) {
            player.sendActionBar(getPrefixedMessage("<red>Musisz się zalogować, aby to zrobić! Użyj /login lub /register</red>"));
        }
    }

    private void checkLoginStatus(Player player, boolean cancelEvent) {
        if (player.hasPermission("hypecodelogowanie.bypass")) {
            loggedInPlayers.add(player.getUniqueId()); // Log them in silently if they have bypass
            return;
        }
        if (!loggedInPlayers.contains(player.getUniqueId())) {
            if (cancelEvent) {
                // For events that support setCancelled(), use it.
                // This method is generic, so we'll just indicate cancellation via message.
                // Actual event cancellation needs to be done in specific event handlers.
            }
            player.sendActionBar(getPrefixedMessage("<red>Musisz się zalogować, aby to zrobić! Użyj /login lub /register</red>"));
        }
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        if (event.getFrom().getBlockX() == event.getTo().getBlockX() &&
                event.getFrom().getBlockY() == event.getTo().getBlockY() &&
                event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return; // Only cancel actual movement, not just looking around
        }
        checkLoginStatus(event.getPlayer(), event);
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        checkLoginStatus(event.getPlayer(), true);
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        checkLoginStatus(event.getPlayer(), true);
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        checkLoginStatus(event.getPlayer(), true);
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) {
            checkLoginStatus(player, true);
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        checkLoginStatus(event.getPlayer(), true);
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String command = event.getMessage().split(" ")[0].toLowerCase();

        if (!loggedInPlayers.contains(player.getUniqueId())) {
            // Allow only /register and /login commands
            if (!command.equals("/register") && !command.equals("/login") && !player.hasPermission("hypecodelogowanie.bypass")) {
                event.setCancelled(true);
                player.sendActionBar(getPrefixedMessage("<red>Musisz się zalogować, aby używać komend! Użyj /login lub /register</red>"));
            }
        }
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            checkLoginStatus(player, true);
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) {
            checkLoginStatus(player, true);
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
        if (event.getEntity() instanceof Player player) {
            checkLoginStatus(player, true);
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onEntityTarget(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player) {
            checkLoginStatus(player, true);
            if (!loggedInPlayers.contains(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        checkLoginStatus(event.getPlayer(), true);
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }
}
