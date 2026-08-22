package pl.hypecode.caseplugin.command;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.gui.CaseEditorGui;
import pl.hypecode.caseplugin.gui.CasePreviewGui;
import pl.hypecode.caseplugin.model.CaseModel;
import pl.hypecode.caseplugin.util.ChatUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class CaseCommand implements CommandExecutor, TabCompleter {
    private final HypeCasePlugin plugin;

    public CaseCommand(HypeCasePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("create")) {
            if (!sender.hasPermission("hypecode.case.admin")) {
                sender.sendMessage(ChatUtil.prefixed("&cBrak uprawnien!"));
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage(ChatUtil.prefixed("&cUzycie: /" + label + " create <nazwa>"));
                return true;
            }
            String name = args[1];
            if (plugin.getCaseManager().createCase(name)) {
                sender.sendMessage(ChatUtil.prefixed("&aPomyslnie utworzono nowa skrzynke: &e" + name));
            } else {
                sender.sendMessage(ChatUtil.prefixed("&cSkrzynka o takiej nazwie juz istnieje!"));
            }
            return true;
        }

        if (sub.equals("edit")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatUtil.prefixed("&cKomenda tylko dla graczy!"));
                return true;
            }
            if (!player.hasPermission("hypecode.case.admin")) {
                player.sendMessage(ChatUtil.prefixed("&cBrak uprawnien!"));
                return true;
            }
            if (args.length < 2) {
                player.sendMessage(ChatUtil.prefixed("&cUzycie: /" + label + " edit <nazwa>"));
                return true;
            }
            CaseModel crate = plugin.getCaseManager().getCase(args[1]);
            if (crate == null) {
                player.sendMessage(ChatUtil.prefixed("&cTaka skrzynka nie istnieje!"));
                return true;
            }
            player.openInventory(new CaseEditorGui(plugin, crate).getInventory());
            return true;
        }

        if (sub.equals("setlocation")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatUtil.prefixed("&cKomenda tylko dla graczy!"));
                return true;
            }
            if (!player.hasPermission("hypecode.case.admin")) {
                player.sendMessage(ChatUtil.prefixed("&cBrak uprawnien!"));
                return true;
            }
            if (args.length < 2) {
                player.sendMessage(ChatUtil.prefixed("&cUzycie: /" + label + " setlocation <nazwa>"));
                return true;
            }
            CaseModel crate = plugin.getCaseManager().getCase(args[1]);
            if (crate == null) {
                player.sendMessage(ChatUtil.prefixed("&cTaka skrzynka nie istnieje!"));
                return true;
            }
            Block target = player.getTargetBlockExact(6);
            if (target == null || target.getType().isAir()) {
                player.sendMessage(ChatUtil.prefixed("&cMusisz patrzec na blok!"));
                return true;
            }
            crate.addLocation(target.getLocation());
            plugin.getCaseManager().save();
            player.sendMessage(ChatUtil.prefixed("&aUstawiono lokalizacje dla skrzynki &e" + crate.getId() + " &ana bloku: &7"
                    + target.getX() + ", " + target.getY() + ", " + target.getZ()));
            return true;
        }

        if (sub.equals("removelocation")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatUtil.prefixed("&cKomenda tylko dla graczy!"));
                return true;
            }
            if (!player.hasPermission("hypecode.case.admin")) {
                player.sendMessage(ChatUtil.prefixed("&cBrak uprawnien!"));
                return true;
            }
            Block target = player.getTargetBlockExact(6);
            if (target == null || target.getType().isAir()) {
                player.sendMessage(ChatUtil.prefixed("&cMusisz patrzec na blok ze skrzynka!"));
                return true;
            }
            CaseModel existing = plugin.getCaseManager().getCaseByLocation(target.getLocation());
            if (existing != null) {
                existing.removeLocation(target.getLocation());
                plugin.getCaseManager().save();
                player.sendMessage(ChatUtil.prefixed("&aUsunieto lokalizacje skrzynki &e" + existing.getId()));
            } else {
                player.sendMessage(ChatUtil.prefixed("&cTen blok nie jest przypisany do zadnej skrzynki!"));
            }
            return true;
        }

        if (sub.equals("give")) {
            if (!sender.hasPermission("hypecode.case.admin")) {
                sender.sendMessage(ChatUtil.prefixed("&cBrak uprawnien!"));
                return true;
            }
            if (args.length < 4) {
                sender.sendMessage(ChatUtil.prefixed("&cUzycie: /" + label + " give <nick/all> <nazwa_skrzynki> <ilosc>"));
                return true;
            }
            String targetName = args[1];
            String caseName = args[2];
            int amount;
            try {
                amount = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                sender.sendMessage(ChatUtil.prefixed("&cIlosc musi byc liczba!"));
                return true;
            }
            CaseModel crate = plugin.getCaseManager().getCase(caseName);
            if (crate == null) {
                sender.sendMessage(ChatUtil.prefixed("&cSkrzynka o nazwie &e" + caseName + " &cnie istnieje!"));
                return true;
            }
            ItemStack key = plugin.getKeyManager().createKey(crate, amount);
            if (targetName.equalsIgnoreCase("all")) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.getInventory().addItem(key.clone()).values().forEach(rest ->
                            p.getWorld().dropItemNaturally(p.getLocation(), rest));
                    p.sendMessage(ChatUtil.prefixed("&aOtrzymales &e" + amount + "x &aklucz do skrzynki &e" + crate.getDisplayName() + "&a!"));
                }
                sender.sendMessage(ChatUtil.prefixed("&aRozdano po &e" + amount + "x &akluczy do skrzynki &e" + crate.getDisplayName() + " &adla wszystkich graczy!"));
            } else {
                Player target = Bukkit.getPlayer(targetName);
                if (target == null) {
                    sender.sendMessage(ChatUtil.prefixed("&cGracz &e" + targetName + " &cjest offline!"));
                    return true;
                }
                target.getInventory().addItem(key).values().forEach(rest ->
                        target.getWorld().dropItemNaturally(target.getLocation(), rest));
                target.sendMessage(ChatUtil.prefixed("&aOtrzymales &e" + amount + "x &aklucz do skrzynki &e" + crate.getDisplayName() + "&a!"));
                sender.sendMessage(ChatUtil.prefixed("&aWreczono &e" + amount + "x &akluczy dla gracza &e" + target.getName()));
            }
            return true;
        }

        if (sub.equals("preview")) {
            if (!(sender instanceof Player player)) return true;
            if (args.length < 2) {
                player.sendMessage(ChatUtil.prefixed("&cUzycie: /" + label + " preview <nazwa>"));
                return true;
            }
            CaseModel crate = plugin.getCaseManager().getCase(args[1]);
            if (crate == null) {
                player.sendMessage(ChatUtil.prefixed("&cTaka skrzynka nie istnieje!"));
                return true;
            }
            new CasePreviewGui(plugin, crate).open(player);
            return true;
        }

        sendHelp(sender, label);
        return true;
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage(ChatUtil.color("&8--- &5&lHYPE&f&lCODE &7(Pomoc) &8---"));
        sender.sendMessage(ChatUtil.color("&e/" + label + " create <nazwa> &7- Tworzy nowa skrzynke"));
        sender.sendMessage(ChatUtil.color("&e/" + label + " edit <nazwa> &7- Edycja dropu i procentow w GUI"));
        sender.sendMessage(ChatUtil.color("&e/" + label + " setlocation <nazwa> &7- Ustawia skrzynke na bloku"));
        sender.sendMessage(ChatUtil.color("&e/" + label + " removelocation &7- Usuwa skrzynke z bloku"));
        sender.sendMessage(ChatUtil.color("&e/" + label + " give <nick/all> <nazwa> <ilosc> &7- Daje klucze"));
        sender.sendMessage(ChatUtil.color("&e/" + label + " preview <nazwa> &7- Podglad skrzynki"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = Arrays.asList("create", "edit", "setlocation", "removelocation", "give", "preview");
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase())).collect(Collectors.toList());
        }
        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("give")) {
                List<String> list = new ArrayList<>();
                list.add("all");
                for (Player p : Bukkit.getOnlinePlayers()) {
                    list.add(p.getName());
                }
                return list.stream().filter(s -> s.toLowerCase().startsWith(args[1].toLowerCase())).collect(Collectors.toList());
            }
            if (args[0].equalsIgnoreCase("edit") || args[0].equalsIgnoreCase("setlocation") || args[0].equalsIgnoreCase("preview")) {
                return plugin.getCaseManager().getAllCases().stream()
                        .map(CaseModel::getId)
                        .filter(s -> s.startsWith(args[1].toLowerCase()))
                        .collect(Collectors.toList());
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            return plugin.getCaseManager().getAllCases().stream()
                    .map(CaseModel::getId)
                    .filter(s -> s.startsWith(args[2].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("give")) {
            return Arrays.asList("1", "5", "10", "32", "64");
        }
        return Collections.emptyList();
    }
}
