package pl.hypecode.logowanie.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.hypecode.logowanie.manager.LoginManager;

public class RegisterCommand implements CommandExecutor {

    private final LoginManager loginManager;

    public RegisterCommand(LoginManager loginManager) {
        this.loginManager = loginManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(Component.text("Nie możesz używać tej komendy z konsoli.", NamedTextColor.RED));
            return true;
        }

        Player player = (Player) sender;

        if (args.length != 2) {
            player.sendMessage(Component.text("Użycie: /register <haslo> <powtorz_haslo>", NamedTextColor.RED));
            return true;
        }

        String password = args[0];
        String confirmPassword = args[1];

        loginManager.attemptRegister(player, password, confirmPassword);
        return true;
    }
}
