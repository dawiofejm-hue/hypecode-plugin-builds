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
        Objects.requireNonNull(getCommand(