package pl.dawio.hypecodeanarchiacustomitems;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class AnarchiaCustomItemsCommand implements CommandExecutor, TabCompleter {
    private final HypecodeAnarchiaCustomItems plugin;
    private final CustomItemManager itemManager;
    private final RegionManager regionManager;

    public AnarchiaCustomItemsCommand(HypecodeAnarchiaCustomItems plugin, CustomItemManager itemManager, RegionManager regionManager) {
        this.plugin = plugin;
        this.itemManager = itemManager;
        this.regionManager = regionManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessages().send(sender, "commands.player-only");
            return true;
        }

        if (args.length > 0 && "region".equalsIgnoreCase(args[0])) {
            return handleRegionCommand(player, args);
        }
        if (!player.hasPermission("hypecode.admin")) {
            plugin.getMessages().send(player, "commands.no-admin");
            return true;
        }

        itemManager.openMenu(player, 0);
        return true;
    }

    private boolean handleRegionCommand(Player player, String[] args) {
        if (!player.hasPermission("hypecode.region")) {
            plugin.getMessages().send(player, "commands.no-region");
            return true;
        }
        if (args.length == 1 || "list".equalsIgnoreCase(args[1])) {
            regionManager.openMenu(player, 0);
            return true;
        }
        if ("wand".equalsIgnoreCase(args[1])) {
            player.getInventory().addItem(regionManager.createWand()).values()
                    .forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            plugin.getMessages().send(player, "region.wand-received");
            return true;
        }
        if ("create".equalsIgnoreCase(args[1])) {
            if (args.length != 4 || !("spawn".equalsIgnoreCase(args[3]) || "pvp".equalsIgnoreCase(args[3]) || "custom".equalsIgnoreCase(args[3]))) {
                plugin.getMessages().send(player, "region.create-usage");
                return true;
            }
            if (regionManager.hasRegion(args[2])) {
                plugin.getMessages().send(player, "region.already-exists", "name", args[2]);
                return true;
            }
            if (regionManager.createRegion(args[2], args[3], player) == null) {
                plugin.getMessages().send(player, "region.select-points");
                return true;
            }
            plugin.getMessages().send(player, "region.created", "name", args[2]);
            regionManager.openMenu(player, 0);
            return true;
        }
        if ("delete".equalsIgnoreCase(args[1])) {
            if (args.length != 3) {
                plugin.getMessages().send(player, "region.delete-usage");
                return true;
            }
            if (!regionManager.deleteRegion(args[2])) {
                plugin.getMessages().send(player, "region.not-exists", "name", args[2]);
                return true;
            }
            plugin.getMessages().send(player, "region.deleted", "name", args[2]);
            return true;
        }
        plugin.getMessages().send(player, "region.usage");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return match(args[0], Collections.singletonList("region"));
        }
        if (!"region".equalsIgnoreCase(args[0])) {
            return Collections.emptyList();
        }
        if (args.length == 2) {
            return match(args[1], Arrays.asList("wand", "create", "list", "delete"));
        }
        if (args.length == 3 && "delete".equalsIgnoreCase(args[1])) {
            return match(args[2], regionManager.getRegionNames());
        }
        if (args.length == 4 && "create".equalsIgnoreCase(args[1])) {
            return match(args[3], Arrays.asList("spawn", "pvp", "custom"));
        }
        return Collections.emptyList();
    }

    private List<String> match(String input, List<String> values) {
        List<String> matches = new ArrayList<>();
        String prefix = input.toLowerCase(Locale.ROOT);
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                matches.add(value);
            }
        }
        return matches;
    }
}
