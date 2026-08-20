package io.hypecode.logowanie.listeners;

import io.hypecode.logowanie.HypecodeLogowanie;
import io.hypecode.logowanie.manager.LoginManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class PlayerListener implements Listener {

    private final HypecodeLogowanie plugin;
    private final LoginManager loginManager;
    private final Set<UUID> playerBlockedFromMovement = new HashSet<>();
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public PlayerListener(HypecodeLogowanie plugin, LoginManager loginManager) {
        this.plugin = plugin;
        this.loginManager = loginManager;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerUuid = player.getUniqueId();
        String playerName = player.getName();

        boolean isPremium = loginManager.isPremiumPlayer(playerUuid);
        boolean isRegistered = loginManager.getDatabaseManager().isRegistered(playerName);

        if (isPremium) {
            // Jeśli gracz premium ma nick zajęty przez gracza cracked, usuwamy konto cracked.
            if (isRegistered && !loginManager.getDatabaseManager().isPremium(playerName)) {
                plugin.getLogger().info("Wykryto konflikt nicku: Gracz PREMIUM " + playerName + " (UUID: " + playerUuid + ") zajmuje nick gracza CRACKED. Usuwanie konta CRACKED.");
                loginManager.getDatabaseManager().deletePlayer(playerName);
            }
            loginManager.autoLoginPremium(player);
            playerBlockedFromMovement.remove(playerUuid); // Odblokuj ruch jeśli był z jakiegoś powodu zablokowany
        } else { // Gracz cracked
            loginManager.playerNeedsAuthentication(player, isRegistered);
            playerBlockedFromMovement.add(playerUuid);

            // Uruchom task sprawdzający timeout logowania
            new BukkitRunnable() {
                int countdown = plugin.getConfig().getInt("login-timeout-seconds", 30);
                @Override
                public void run() {
                    if (!player.isOnline() || loginManager.isLoggedIn(playerUuid)) {
                        this.cancel();
                        playerBlockedFromMovement.remove(playerUuid);
                        return;
                    }
                    if (countdown <= 0) {
                        player.kick(miniMessage.deserialize("<red>Minął czas na logowanie/rejestrację!</red>"));
                        playerBlockedFromMovement.remove(playerUuid);
                        this.cancel();
                    } else {
                        // Możesz wysłać przypomnienie co kilka sekund
                        if (countdown % 10 == 0 || countdown <= 5) {
                            player.sendMessage(miniMessage.deserialize("<yellow>Pozostalo <gold>" + countdown + "</gold> sekund na logowanie/rejestracje.</yellow>"));
                        }
                        countdown--;
                    }
                }
            }.runTaskTimer(plugin, 20L, 20L);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        loginManager.removePlayerFromLoginTracking(player.getUniqueId());
        playerBlockedFromMovement.remove(player.getUniqueId());
    }

    @EventHandler
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String message = event.getMessage().toLowerCase();

        // Jeśli gracz nie jest zalogowany (cracked), pozwalamy tylko na komendy /login i /register.
        if (!loginManager.isLoggedIn(player.getUniqueId())) {
            if (!message.startsWith("/login ") && !message.startsWith("/register ")) {
                player.sendMessage(miniMessage.deserialize("<red>Najpierw musisz sie zalogowac lub zarejestrowac! Uzyj /login <haslo> lub /register <haslo> <haslo>.</red>"));
                event.setCancelled(true);
            }
        } else {
            // Jeśli gracz jest zalogowany (szczególnie premium, ale dotyczy wszystkich zalogowanych),
            // blokujemy użycie /login i /register.
            if (message.startsWith("/login ") || message.startsWith("/register ")) {
                player.sendMessage(miniMessage.deserialize("<red>Nie mozesz uzyc tej komendy, jestes juz zalogowany.</red>"));
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();

        // Jeśli gracz jest zablokowany z ruchu (niezalogowany cracked), anuluj ruch.
        if (playerBlockedFromMovement.contains(player.getUniqueId())) {
            // Sprawdź, czy ruch jest znaczący (uniknięcie problemów z mikro-ruchami).
            if (event.getFrom().getX() != event.getTo().getX() ||
                    event.getFrom().getY() != event.getTo().getY() ||
                    event.getFrom().getZ() != event.getTo().getZ()) {
                event.setCancelled(true);
            }
        }
    }
}