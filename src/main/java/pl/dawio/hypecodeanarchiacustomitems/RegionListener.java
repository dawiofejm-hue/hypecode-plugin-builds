package pl.dawio.hypecodeanarchiacustomitems;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public final class RegionListener implements Listener {
    private final HypecodeAnarchiaCustomItems plugin;
    private final RegionManager regionManager;

    public RegionListener(HypecodeAnarchiaCustomItems plugin, RegionManager regionManager) {
        this.plugin = plugin;
        this.regionManager = regionManager;
    }

    @EventHandler
    public void onWandUse(PlayerInteractEvent event) {
        if (!regionManager.isWand(event.getItem()) || event.getClickedBlock() == null) {
            return;
        }
        if (event.getAction() != Action.LEFT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        Location location = event.getClickedBlock().getLocation();
        boolean first = event.getAction() == Action.LEFT_CLICK_BLOCK;
        regionManager.setSelection(player, location, first);
        plugin.getMessages().send(player, first ? "region.point-one" : "region.point-two",
                "x", String.valueOf(location.getBlockX()),
                "y", String.valueOf(location.getBlockY()),
                "z", String.valueOf(location.getBlockZ()));
    }

    @EventHandler
    public void onRegionMenuClick(InventoryClickEvent event) {
        Inventory inventory = event.getInventory();
        if (!regionManager.isMenu(inventory) && !regionManager.isRegionBlocksMenu(inventory) && !regionManager.isBlockedItemsMenu(inventory)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player) || event.getRawSlot() < 0 || event.getRawSlot() >= inventory.getSize()) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (regionManager.isBlockedItemsMenu(inventory)) {
            String regionName = regionManager.getBlockedItemsMenuRegion(inventory);
            if (event.getRawSlot() == regionManager.getSlot("regions.items-menu.back-button", 49)) {
                regionManager.openRegionBlocksMenu(player, regionName, 0);
            } else if (event.getRawSlot() == regionManager.getSlot("regions.items-menu.previous-button", 45)) {
                regionManager.openBlockedItemsMenu(player, regionName, regionManager.getBlockedItemsMenuPage(inventory) - 1);
            } else if (event.getRawSlot() == regionManager.getSlot("regions.items-menu.next-button", 53)) {
                regionManager.openBlockedItemsMenu(player, regionName, regionManager.getBlockedItemsMenuPage(inventory) + 1);
            } else if (regionManager.isItemsItemSlot(event.getRawSlot())) {
                ItemStack item = event.getCurrentItem();
                String itemId = item == null ? null : plugin.getItemManager().getId(item);
                if (itemId != null) {
                    boolean blocked = regionManager.toggleBlockedItem(regionName, itemId);
                    plugin.getMessages().send(player, blocked ? "region.item-blocked" : "region.item-unblocked", "item", item.getItemMeta().getDisplayName(), "region", regionName);
                    regionManager.openBlockedItemsMenu(player, regionName, regionManager.getBlockedItemsMenuPage(inventory));
                }
            }
            return;
        }
        if (regionManager.isRegionBlocksMenu(inventory)) {
            String regionName = regionManager.getRegionBlocksMenuRegion(inventory);
            if (event.getRawSlot() == regionManager.getSlot("regions.blocks-menu.previous-button", 45)) {
                regionManager.openRegionBlocksMenu(player, regionName, regionManager.getRegionBlocksMenuPage(inventory) - 1);
            } else if (event.getRawSlot() == regionManager.getSlot("regions.blocks-menu.type-button", 47)) {
                regionManager.cycleRegionType(regionName);
                regionManager.openRegionBlocksMenu(player, regionName, regionManager.getRegionBlocksMenuPage(inventory));
            } else if (event.getRawSlot() == regionManager.getSlot("regions.blocks-menu.back-button", 48)) {
                regionManager.openMenu(player, 0);
            } else if (event.getRawSlot() == regionManager.getSlot("regions.blocks-menu.add-button", 49)) {
                regionManager.openBlockedItemsMenu(player, regionName, 0);
            } else if (event.getRawSlot() == regionManager.getSlot("regions.blocks-menu.next-button", 53)) {
                regionManager.openRegionBlocksMenu(player, regionName, regionManager.getRegionBlocksMenuPage(inventory) + 1);
            }
            return;
        }
        if (event.getRawSlot() == regionManager.getSlot("regions.list-menu.close-button", 49)) {
            player.closeInventory();
        } else if (event.getRawSlot() == regionManager.getSlot("regions.list-menu.instructions-button", 50)) {
            regionManager.openInstructions(player);
        } else if (event.getRawSlot() == regionManager.getSlot("regions.list-menu.previous-button", 45)) {
            regionManager.openMenu(player, regionManager.getMenuPage(inventory) - 1);
        } else if (event.getRawSlot() == regionManager.getSlot("regions.list-menu.next-button", 53)) {
            regionManager.openMenu(player, regionManager.getMenuPage(inventory) + 1);
        } else if (regionManager.isListItemSlot(event.getRawSlot())) {
            String regionName = regionManager.getRegionNameAt(inventory, event.getRawSlot());
            if (regionName == null) {
                return;
            }
            if (event.isRightClick()) {
                if (regionManager.deleteRegion(regionName)) {
                    plugin.getMessages().send(player, "region.deleted", "name", regionName);
                    regionManager.openMenu(player, regionManager.getMenuPage(inventory));
                }
            } else {
                regionManager.openRegionBlocksMenu(player, regionName, 0);
            }
        }
    }
}
