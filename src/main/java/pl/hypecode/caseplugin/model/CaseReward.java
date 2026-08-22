package pl.hypecode.caseplugin.model;

import org.bukkit.inventory.ItemStack;

public class CaseReward {
    private ItemStack item;
    private double chance;

    public CaseReward(ItemStack item, double chance) {
        this.item = item.clone();
        this.chance = chance;
    }

    public ItemStack getItem() {
        return item.clone();
    }

    public void setItem(ItemStack item) {
        this.item = item.clone();
    }

    public double getChance() {
        return chance;
    }

    public void setChance(double chance) {
        this.chance = Math.max(0.01, chance);
    }
}
