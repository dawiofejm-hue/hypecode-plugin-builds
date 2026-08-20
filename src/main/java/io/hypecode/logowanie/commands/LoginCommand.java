package io.hypecode.logowanie.commands;

import io.hypecode.logowanie.HypecodeLogowanie;
import io.hypecode.logowanie.manager.LoginManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class LoginCommand implements CommandExecutor {

    private final HypecodeLogowanie plugin;
    private final LoginManager loginManager;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public LoginCommand(HypecodeLogowanie plugin, LoginManager loginManager) {
        this.plugin = plugin;
        this.loginManager = loginManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Ta komenda moze byc uzywana tylko przez graczy.").color(TextColor.color(0xFF5555)));
            return true;
        }

        // Gracze premium nie powinni móc używać komend /login i /register.
        if (loginManager.isPremiumPlayer(player.getUniqueId())) {
            player.sendMessage(miniMessage.deserialize("<red>Nie mozesz uzyc tej komendy, jestes zalogowany jako gracz PREMIUM.</red>"));
            return true;
        }

        // Sprawdź, czy gracz jest już zalogowany (może to się zdarzyć, np. po automatycznym zalogowaniu). 
        // Choć premium nie mogą tej komendy użyć, upewnijmy się dla cracked graczy, że nie próbują logować się ponownie.
        if (loginManager.isLoggedIn(player.getUniqueId())) {
            player.sendMessage(miniMessage.deserialize("<green>Jestes juz zalogowany.</green>"));
            return true;
        }

        if (args.length != 1) {
            player.sendMessage(miniMessage.deserialize("<red>Uzycie: /login <haslo></red>"));
            return true;
        }

        String password = args[0];
        loginManager.attemptLogin(player, password);
        return true;
    }
}