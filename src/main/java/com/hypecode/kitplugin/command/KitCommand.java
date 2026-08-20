package com.hypecode.kitplugin.command;

import com.hypecode.kitplugin.KitPlugin;
import com.hypecode.kitplugin.gui.KitGUI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class KitCommand implements CommandExecutor {

    private final KitPlugin plugin;

    public KitCommand(KitPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Tylko gracze moga uzywac tej komendy!", NamedTextColor.RED));
            return true;
        }

        if (!player.hasPermission("kitplugin.use")) {
            player.sendMessage(Component.text("Nie masz uprawnien do uzywania tej komendy.", NamedTextColor.RED));
            return true;
        }

        if (args.length == 0) {
            // Open the kit selection GUI
            KitGUI kitGUI = new KitGUI(plugin);
            kitGUI.open(player);
        } else if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (player.hasPermission("kitplugin.admin")) {
                plugin.getKitManager().loadKits();
                player.sendMessage(Component.text("Kity zostaly przeladowane.", NamedTextColor.GREEN));
            } else {
                player.sendMessage(Component.text("Nie masz uprawnien do przeladowania kitow.", NamedTextColor.RED));
            }
        } else {
            player.sendMessage(Component.text("Uzycie: /kit [reload]", NamedTextColor.YELLOW));
        }
        return true;
    }
}
