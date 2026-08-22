package pl.dawio.hypecodeanarchiacustomitems;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class CustomItemsMenuHolder implements InventoryHolder {
    private final int page;

    public CustomItemsMenuHolder(int page) {
        this.page = page;
    }

    public int getPage() {
        return page;
    }

    @Override
    public Inventory getInventory() {
        return null;
    }
}
