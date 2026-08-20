package pl.hypecode.logowanie.listener;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import pl.hypecode.logowanie.HypecodeLogowanie;
import pl.hypecode.logowanie.manager.LoginManager;
import pl.hypecode.logowanie.util.ChatUtil;

public class PlayerEventsListener implements Listener {

    private final HypecodeLogowanie plugin;
    private final LoginManager loginManager;
    private final ChatUtil chatUtil;

    public PlayerEventsListener(HypecodeLogowanie plugin, LoginManager loginManager, ChatUtil chatUtil) {
        this.plugin = plugin;
        this.loginManager = loginManager;
        this.chatUtil = chatUtil;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // Logika handlePlayerJoin jest teraz wywoływana przez LoginManager, który dostaje dane z proxy
        // Tutaj jedynie upewniamy się, że gracz jest prawidłowo oznaczony
        loginManager.initialPlayerSetup(player); // Nowa metoda do wstępnej konfiguracji
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        // Jeśli gracz jest jeszcze na etapie logowania i próbuje się poruszyć
        if (loginManager.isPendingLogin(player.getUniqueId())) {
            // Sprawdzamy, czy zmieniła się tylko kamera (mouse look)
            if (event.getFrom().getX() != event.getTo().getX() ||
                event.getFrom().getY() != event.getTo().getY() ||
                event.getFrom().getZ() != event.getTo().getZ()) {
                event.setCancelled(true); // Blokuje ruch
                player.sendMessage(chatUtil.getMessage("login_required"));
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String command = event.getMessage().toLowerCase();

        // Jeśli gracz jest premium i próbuje użyć /login lub /register
        if (loginManager.isPremium(player.getUniqueId()) && (command.startsWith("/login") || command.startsWith("/register"))) {
            event.setCancelled(true);
            player.sendMessage(chatUtil.getMessage("premium_blocked_login_commands"));
            return;
        }

        // Jeśli gracz oczekuje na zalogowanie i używa komendy innej niż /login lub /register
        if (loginManager.isPendingLogin(player.getUniqueId()) && !(command.startsWith("/login") || command.startsWith("/register"))) {
            event.setCancelled(true);
            player.sendMessage(chatUtil.getMessage("command_blocked_not_logged_in"));
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        loginManager.removePendingLogin(player.getUniqueId());
    }
}
