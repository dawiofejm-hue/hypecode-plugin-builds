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

public class PlayerEventsListener implements Listener {

    private final HypecodeLogowanie plugin;
    private final LoginManager loginManager;

    public PlayerEventsListener(HypecodeLogowanie plugin, LoginManager loginManager) {
        this.plugin = plugin;
        this.loginManager = loginManager;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        loginManager.handlePlayerJoin(player);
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
                player.sendMessage(Component.text("Musisz się zalogować/zarejestrować zanim będziesz mógł się poruszyć!", NamedTextColor.RED));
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
            player.sendMessage(Component.text("Jesteś graczem premium, zostałeś zalogowany automatycznie. Nie musisz używać tych komend.", NamedTextColor.GREEN));
            return;
        }

        // Jeśli gracz oczekuje na zalogowanie i używa komendy innej niż /login lub /register
        if (loginManager.isPendingLogin(player.getUniqueId()) && !(command.startsWith("/login") || command.startsWith("/register"))) {
            event.setCancelled(true);
            player.sendMessage(Component.text("Musisz się zalogować/zarejestrować zanim będziesz mógł używać komend.", NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        loginManager.removePendingLogin(player.getUniqueId());
    }
}
