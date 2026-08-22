package pl.hypecode.caseplugin.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.model.CaseModel;
import pl.hypecode.caseplugin.model.CaseReward;
import pl.hypecode.caseplugin.util.ChatUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class CasePreviewGui implements InventoryHolder {
    private final HypeCasePlugin plugin;
    private final CaseModel crate;
    private final Inventory inventory;

    public CasePreviewGui(HypeCasePlugin plugin, CaseModel crate) {
        this.plugin = plugin;
        this.crate = crate;
        this.inventory = Bukkit.createInventory(this, 54, ChatUtil.color("&8PODGLAD SKRZYNKI &a" + crate.getDisplayName()));
        build();
    }

    private void build() {
        List<CaseReward> rewards = crate.getRewards();
        int rewardIndex = 0;
        for (int i = 0; i < 45 && rewardIndex < rewards.size(); i++) {
            CaseReward reward = rewards.get(rewardIndex++);
            ItemStack display = reward.getItem().clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add("");
                lore.add(ChatUtil.color("&8» &7Szansa na drop: &a" + String.format("%.2f", reward.getChance()) + "%"));
                meta.setLore(lore);
                display.setItemMeta(meta);
            }
            inventory.setItem(i, display);
        }

        ItemStack blackGlass = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta bgMeta = blackGlass.getItemMeta();
        if (bgMeta != null) {
            bgMeta.setDisplayName(ChatUtil.color("&7"));
            blackGlass.setItemMeta(bgMeta);
        }
        for (int slot = 45; slot < 54; slot++) {
            inventory.setItem(slot, blackGlass);
        }

        ItemStack greenBanner = new ItemStack(Material.GREEN_BANNER);
        ItemMeta gbMeta = greenBanner.getItemMeta();
        if (gbMeta != null) {
            gbMeta.setDisplayName(ChatUtil.color("&a&lOTWÓRZ Z ANIMACJA"));
            gbMeta.setLore(ChatUtil.color(Arrays.asList("&8» &f&lKLIKNIJ, ABY OTWORZYĆ")));
            greenBanner.setItemMeta(gbMeta);
        }
        inventory.setItem(46, greenBanner);
        inventory.setItem(47, greenBanner);

        ItemStack cart = new ItemStack(Material.CHEST_MINECART);
        ItemMeta cartMeta = cart.getItemMeta();
        if (cartMeta != null) {
            cartMeta.setDisplayName(ChatUtil.color("&6&lOTWARCIE MASOWE"));
            cartMeta.setLore(ChatUtil.color(Arrays.asList("&8» &f&lKLIKNIJ, ABY PRZEJŚĆ")));
            cart.setItemMeta(cartMeta);
        }
        inventory.setItem(49, cart);

        ItemStack purpleBanner = new ItemStack(Material.PURPLE_BANNER);
        ItemMeta pbMeta = purpleBanner.getItemMeta();
        if (pbMeta != null) {
            pbMeta.setDisplayName(ChatUtil.color("&d&lOTWÓRZ BEZ ANIMACJI"));
            pbMeta.setLore(ChatUtil.color(Arrays.asList("&8» &f&lKLIKNIJ, ABY OTWORZYĆ")));
            purpleBanner.setItemMeta(pbMeta);
        }
        inventory.setItem(51, purpleBanner);
        inventory.setItem(52, purpleBanner);
    }

    public void open(Player player) {
        player.openInventory(inventory);
    }

    public CaseModel getCrate() {
        return crate;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
