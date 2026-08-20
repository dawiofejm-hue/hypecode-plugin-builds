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

        // Load premium players for offline mode
        List<String> premiumPlayersList = getConfig().getStringList("settings.premium-players");
        premiumPlayerNames = premiumPlayersList.stream()
                .map(String::toLowerCase) // Ensure case-insensitivity
                .collect(Collectors.toSet());

        // Check online mode status of the server
        isOnlineMode = Bukkit.getServer().getOnlineMode();

        // Initialize data file and load passwords
        dataFile = new File(getDataFolder(), "playerdata.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Could not create playerdata.yml file: " + e.getMessage());
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        // Load existing player passwords from file
        for (String key : dataConfig.getKeys(false)) {
            playerPasswords.put(key, dataConfig.getString(key));
        }

        // Register event listener
        getServer().getPluginManager().registerEvents(this, this);

        // Register commands
        Objects.requireNonNull(getCommand("register")).setExecutor(this);
        Objects.requireNonNull(getCommand("login")).setExecutor(this);

        // Start login timeout task
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (UUID playerUUID : playerJoinTimes.keySet()) {
                Player player = Bukkit.getPlayer(playerUUID);
                if (player != null && !loggedInPlayers.contains(playerUUID)) {
                    long joinTime = playerJoinTimes.getOrDefault(playerUUID, 0L);
                    if (System.currentTimeMillis() - joinTime > loginTimeoutSeconds * 1000) {
                        player.kick(miniMessage.deserialize(serverName + " <red>Czas na zalogowanie/zarejestrowanie minął!"));
                    }
                }
            }
        }, 20L, 20L * 5); // Check every 5 seconds

        getLogger().info("HypecodeLogowanie plugin enabled! Server online mode: " + isOnlineMode);
    }

    @Override
    public void onDisable() {
        // Save all data before shutting down
        savePlayerData();
        getLogger().info("HypecodeLogowanie plugin disabled!");
    }

    private void savePlayerData() {
        dataConfig.getKeys(false).forEach(key -> dataConfig.set(key, null)); // Clear old data
        playerPasswords.forEach((key, value) -> dataConfig.set(key, value));
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            getLogger().severe("Could not save playerdata.yml file: " + e.getMessage());
        }
    }

    // Command handling logic (to be implemented)
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Tylko gracze mogą używać tej komendy.");
            return true;
        }

        Player player = (Player) sender;
        String playerIdentifier = isOnlineMode ? player.getUniqueId().toString() : player.getName().toLowerCase(); // Use lowercase name for offline mode

        if (command.getName().equalsIgnoreCase("register")) {
            if (loggedInPlayers.contains(player.getUniqueId())) {
                player.sendMessage(miniMessage.deserialize(serverName + " <green>Jesteś już zalogowany."));
                return true;
            }
            if (playerPasswords.containsKey(playerIdentifier)) {
                player.sendMessage(miniMessage.deserialize(serverName + " <red>Masz już zarejestrowane konto. Użyj /login."));
                return true;
            }
            if (args.length != 2) {
                player.sendMessage(miniMessage.deserialize(serverName + " <red>Użycie: /register <hasło> <powtórz_hasło>"));
                return true;
            }
            String password = args[0];
            String confirmPassword = args[1];

            if (!password.equals(confirmPassword)) {
                player.sendMessage(miniMessage.deserialize(serverName + " <red>Hasła nie są identyczne."));
                return true;
            }

            // Simple password strength check (optional)
            if (password.length() < 6) {
                player.sendMessage(miniMessage.deserialize(serverName + " <red>Hasło musi mieć co najmniej 6 znaków."));
                return true;
            }

            String hashedPassword = Hashing.sha256()
                    .hashString(password, StandardCharsets.UTF_8)
                    .toString();
            playerPasswords.put(playerIdentifier, hashedPassword);
            savePlayerData();
            loggedInPlayers.add(player.getUniqueId());
            player.sendMessage(miniMessage.deserialize(serverName + " <green>Zarejestrowano pomyślnie! Zostałeś automatycznie zalogowany."));
            sendWelcomeTitle(player);
            return true;

        } else if (command.getName().equalsIgnoreCase("login")) {
            if (loggedInPlayers.contains(player.getUniqueId())) {
                player.sendMessage(miniMessage.deserialize(serverName + " <green>Jesteś już zalogowany."));
                return true;
            }
            if (!playerPasswords.containsKey(playerIdentifier)) {
                player.sendMessage(miniMessage.deserialize(serverName + " <red>Nie masz zarejestrowanego konta. Użyj /register."));
                return true;
            }
            if (args.length != 1) {
                player.sendMessage(miniMessage.deserialize(serverName + " <red>Użycie: /login <hasło>"));
                return true;
            }
            String password = args[0];
            String storedHashedPassword = playerPasswords.get(playerIdentifier);
            String providedHashedPassword = Hashing.sha256()
                    .hashString(password, StandardCharsets.UTF_8)
                    .toString();

            if (providedHashedPassword.equals(storedHashedPassword)) {
                loggedInPlayers.add(player.getUniqueId());
                player.sendMessage(miniMessage.deserialize(serverName + " <green>Zalogowano pomyślnie!"));
                sendWelcomeTitle(player);
            } else {
                player.sendMessage(miniMessage.deserialize(serverName + " <red>Nieprawidłowe hasło."));
            }
            return true;
        }

        return false;
    }

    private void sendWelcomeTitle(Player player) {
        Title title = Title.title(
                miniMessage.deserialize("<gradient:#FF0000:#FFFF00>Witaj na serwerze!</gradient>"),
                miniMessage.deserialize("<white>Życzymy miłej gry</white>"),
                Times.times(Duration.ofMillis(500), Duration.ofMillis(3000), Duration.ofMillis(1000))
        );
        player.showTitle(title);
    }

    // Event handling logic (to be implemented)
    @EventHandler
    public void onPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        // This event runs asynchronously before player fully joins the server.
        // Useful for checking if player is banned or other pre-join checks.
        // We will primarily handle the login/registration process on PlayerJoinEvent.
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerUUID = player.getUniqueId();
        String playerIdentifier = isOnlineMode ? playerUUID.toString() : player.getName().toLowerCase();

        playerJoinTimes.put(playerUUID, System.currentTimeMillis());

        if (player.hasPermission("hypecodelogowanie.bypass")) {
            loggedInPlayers.add(playerUUID);
            player.sendMessage(miniMessage.deserialize(serverName + " <green>Posiadasz uprawnienia bypass, automatycznie zalogowano!"));
            sendWelcomeTitle(player);
            return;
        }

        // Handle premium login logic
        if (enablePremiumLogin) {
            boolean isPremiumUser = false;
            if (isOnlineMode) {
                // In online mode, UUID uniqueness implies premium status
                isPremiumUser = true;
            } else {
                // In offline mode, check against the premiumPlayerNames list
                if (premiumPlayerNames.contains(player.getName().toLowerCase())) {
                    isPremiumUser = true;
                }
            }

            if (isPremiumUser && !playerPasswords.containsKey(playerIdentifier)) {
                // Premium player without a registered password, auto-login
                loggedInPlayers.add(playerUUID);
                player.sendMessage(miniMessage.deserialize(serverName + " <green>Wykryto premium, automatycznie zalogowano!"));
                sendWelcomeTitle(player);
                return;
            }
        }

        if (!playerPasswords.containsKey(playerIdentifier)) {
            player.sendMessage(miniMessage.deserialize(serverName + " <yellow>Witamy! Zarejestruj się używając <green>/register <hasło> <hasło></green>."));
            player.sendMessage(miniMessage.deserialize(serverName + " <red>Nie możesz się poruszać ani wchodzić w interakcje dopóki się nie zarejestrujesz!"));
        } else {
            player.sendMessage(miniMessage.deserialize(serverName + " <yellow>Witaj ponownie! Zaloguj się używając <green>/login <hasło></green>."));
            player.sendMessage(miniMessage.deserialize(serverName + " <red>Nie możesz się poruszać ani wchodzić w interakcje dopóki się nie zalogujesz!"));
        }

        // Teleport player to their current location (to prevent initial movement)
        // or a spawn point if needed, although preventing movement is often preferred.
        // Here, we just prevent interaction.
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerUUID = event.getPlayer().getUniqueId();
        loggedInPlayers.remove(playerUUID);
        playerJoinTimes.remove(playerUUID);
    }

    // Prevent interactions/movement if not logged in
    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            // Check if player actually moved to a different block to avoid canceling small movements (head turns)
            if (event.getFrom().getBlockX() != event.getTo().getBlockX() ||
                event.getFrom().getBlockY() != event.getTo().getBlockY() ||
                event.getFrom().getBlockZ() != event.getTo().getBlockZ()) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            String command = event.getMessage().toLowerCase();
            if (!command.startsWith("/register ") && !command.startsWith("/login ") &&
                !command.startsWith("/help") && !command.startsWith("/?")) { // Allow /help for general info
                event.setCancelled(true);
                event.getPlayer().sendMessage(miniMessage.deserialize(serverName + " <red>Musisz się zalogować/zarejestrować, aby używać komend!"));
            }
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(miniMessage.deserialize(serverName + " <red>Musisz być zalogowany/zarejestrowany, aby niszczyć bloki!"));
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(miniMessage.deserialize(serverName + " <red>Musisz być zalogowany/zarejestrowany, aby stawiać bloki!"));
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(miniMessage.deserialize(serverName + " <red>Musisz być zalogowany/zarejestrowany, aby wchodzić w interakcje!"));
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player) {
            if (!loggedInPlayers.contains(event.getWhoClicked().getUniqueId())) {
                event.setCancelled(true);
                event.getWhoClicked().sendMessage(miniMessage.deserialize(serverName + " <red>Musisz być zalogowany/zarejestrowany, aby używać ekwipunku!"));
            }
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(miniMessage.deserialize(serverName + " <red>Musisz być zalogowany/zarejestrowany, aby wyrzucać przedmioty!"));
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (!loggedInPlayers.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(miniMessage.deserialize(serverName + " <red>Musisz być zalogowany/zarejestrowany, aby zmieniać przedmioty w rękach!"));
        }
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player) {
            if (!loggedInPlayers.contains(event.getEntity().getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player) {
            if (!loggedInPlayers.contains(event.getDamager().getUniqueId())) {
                event.setCancelled(true);
                event.getDamager().sendMessage(miniMessage.deserialize(serverName + " <red>Musisz być zalogowany/zarejestrowany, aby atakować!"));
            }
        }
        if (event.getEntity() instanceof Player) {
            if (!loggedInPlayers.contains(event.getEntity().getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onEntityTargetLivingEntity(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player) {
            if (!loggedInPlayers.contains(event.getTarget().getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }
}
