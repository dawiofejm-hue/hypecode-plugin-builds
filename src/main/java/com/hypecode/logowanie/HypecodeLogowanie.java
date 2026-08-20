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
        serverName = getConfig().getString(