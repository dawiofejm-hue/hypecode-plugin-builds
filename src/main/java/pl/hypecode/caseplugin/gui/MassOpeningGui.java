package pl.hypecode.caseplugin.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.model.CaseModel;
import pl.hypecode.caseplugin.model.CaseReward;
import pl.hypecode.caseplugin.util.ChatUtil;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public class MassOpeningGui implements InventoryHolder {
    private final HypeCasePlugin plugin;
    private final CaseModel crate;
    private final Inventory inventory;

    public MassOpeningGui(HypeCasePlugin plugin, CaseModel crate, Player player) {
        this.plugin = plugin;
        this.crate = crate;
        this.inventory = Bukkit.createInventory(this, 27, ChatUtil.color("&8Otwarcia masowe: &e" + crate.getDisplayName()));
        build(player);
    }

    private void build(Player player) {
        int keysAvailable = plugin.getKeyManager().countKeys(player, crate.getId());

        ItemStack glass = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta gm = glass.getItemMeta();
        if (gm != null) {
            gm.setDisplayName(ChatUtil.color("&7"));
            glass.setItemMeta(gm);
        }
        for (int i = 0; i < 27; i++) {
            inventory.setItem(i, glass);
        }

        inventory.setItem(10, createButton(Material.CHEST_MINECART, 1, "&e&lOTWÓRZ 1x", keysAvailable >= 1));
        inventory.setItem(12, createButton(Material.CHEST_MINECART, 5, "&6&lOTWÓRZ 5x", keysAvailable >= 5));
        inventory.setItem(14, createButton(Material.CHEST_MINECART, 10, "&c&lOTWÓRZ 10x", keysAvailable >= 10));
        inventory.setItem(16, createButton(Material.CHEST_MINECART, Math.max(1, keysAvailable), "&d&lOTWÓRZ WSZYSTKIE (&e" + keysAvailable + "&d)", keysAvailable > 0));

        ItemStack back = new ItemStack(Material.ARROW);
        ItemMeta bm = back.getItemMeta();
        if (bm != null) {
            bm.setDisplayName(ChatUtil.color("&c&lPOWRÓT DO PODGLĄDU"));
            back.setItemMeta(bm);
        }
        inventory.setItem(22, back);
    }

    private ItemStack createButton(Material mat, int amount, String name, boolean canAfford) {
        ItemStack item = new ItemStack(mat, Math.min(64, Math.max(1, amount)));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatUtil.color(name));
            meta.setLore(ChatUtil.color(Arrays.asList(
                    "",
                    canAfford ? "&aKliknij LPM, aby otworzyc skrzynki natychmiastowo!" : "&cPosiadasz za malo kluczy!"
            )));
            item.setItemMeta(meta);
        }
        return item;
    }

    public void handleClick(Player player, int slot) {
        int count = 0;
        int available = plugin.getKeyManager().countKeys(player, crate.getId());

        if (slot == 10) count = 1;
        else if (slot == 12) count = 5;
        else if (slot == 14) count = 10;
        else if (slot == 16) count = available;
        else if (slot == 22) {
            new CasePreviewGui(plugin, crate).open(player);
            return;
        }

        if (count <= 0) return;
        if (available < count) {
            player.sendMessage(ChatUtil.prefixed("&cPotrzebujesz przynajmniej &e" + count + " &ckluczy, aby to otworzyc!"));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            return;
        }

        if (plugin.getKeyManager().removeKeys(player, crate.getId(), count)) {
            player.closeInventory();
            Map<String, Integer> summary = new HashMap<>();

            for (int i = 0; i < count; i++) {
                CaseReward reward = crate.rollReward();
                if (reward != null) {
                    ItemStack won = reward.getItem();
                    player.getInventory().addItem(won.clone()).values().forEach(rest -> 
                            player.getWorld().dropItemNaturally(player.getLocation(), rest));
                    String name = won.hasItemMeta() && won.getItemMeta().hasDisplayName() 
                            ? won.getItemMeta().getDisplayName() : won.getType().name();
                    summary.put(name, summary.getOrDefault(name, 0) + won.getAmount());
                }
            }
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
            player.sendMessage(ChatUtil.prefixed("&a&lOTWARCIE MASOWE (&e" + count + "x&a):"));
            summary.forEach((item, amount) -> player.sendMessage(ChatUtil.color(" &8» &e" + item + " &7x&f" + amount)));
        }
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
