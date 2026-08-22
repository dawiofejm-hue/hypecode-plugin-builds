package pl.dawio.hypecodeanarchiacustomitems;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class RegionBlocksMenuHolder implements InventoryHolder {
    private final String regionName;
    private final int page;

    public RegionBlocksMenuHolder(String regionName, int page) {
        this.regionName = regionName;
        this.page = page;
    }

    public String getRegionName() {
        return regionName;
    }

    public int getPage() {
        return page;
    }

    @Override
    public Inventory getInventory() {
        return null;
    }
}
