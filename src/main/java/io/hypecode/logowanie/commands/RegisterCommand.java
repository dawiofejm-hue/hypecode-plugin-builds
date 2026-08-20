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

public class RegisterCommand implements CommandExecutor {

    private final HypecodeLogowanie plugin;
    private final LoginManager loginManager;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public RegisterCommand(HypecodeLogowanie plugin, LoginManager loginManager) {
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

        // Sprawdź, czy gracz jest już zarejestrowany. Jeśli tak, powinien użyć /login.
        if (loginManager.getDatabaseManager().isRegistered(player.getName())) {
            player.sendMessage(miniMessage.deserialize("<red>Jestes juz zarejestrowany. Uzyj /login <haslo>.</red>"));
            return true;
        }

        if (args.length != 2) {
            player.sendMessage(miniMessage.deserialize("<red>Uzycie: /register <haslo> <powtorz_haslo></red>"));
            return true;
        }

        String password = args[0];
        String confirmPassword = args[1];

        if (!password.equals(confirmPassword)) {
            player.sendMessage(miniMessage.deserialize("<red>Podane hasla nie sa identyczne!</red>"));
            return true;
        }

        loginManager.attemptRegister(player, password);
        return true;
    }
}