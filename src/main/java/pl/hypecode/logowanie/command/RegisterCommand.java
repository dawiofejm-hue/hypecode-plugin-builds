package pl.hypecode.logowanie.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.hypecode.logowanie.manager.LoginManager;
import pl.hypecode.logowanie.util.ChatUtil;

public class RegisterCommand implements CommandExecutor {

    private final LoginManager loginManager;
    private final ChatUtil chatUtil;

    public RegisterCommand(LoginManager loginManager, ChatUtil chatUtil) {
        this.loginManager = loginManager;
        this.chatUtil = chatUtil;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(chatUtil.getMessage("command_console_only"));
            return true;
        }

        Player player = (Player) sender;

        if (args.length != 2) {
            player.sendMessage(chatUtil.getMessage("command_usage_register"));
            return true;
        }

        String password = args[0];
        String confirmPassword = args[1];

        loginManager.attemptRegister(player, password, confirmPassword);
        return true;
    }
}
