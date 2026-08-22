package pl.hypecode.caseplugin.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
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

public class CaseEditorGui implements InventoryHolder {
    private final HypeCasePlugin plugin;
    private final CaseModel crate;
    private final Inventory inventory;

    public CaseEditorGui(HypeCasePlugin plugin, CaseModel crate) {
        this.plugin = plugin;
        this.crate = crate;
        this.inventory = Bukkit.createInventory(this, 54, ChatUtil.color("&8Edytor skrzynki: &6" + crate.getId()));
        refresh();
    }

    public void refresh() {
        inventory.clear();
        List<CaseReward> rewards = crate.getRewards();
        for (int i = 0; i < Math.min(45, rewards.size()); i++) {
            CaseReward r = rewards.get(i);
            ItemStack is = r.getItem().clone();
            ItemMeta meta = is.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add("");
                lore.add(ChatUtil.color("&6Aktualna szansa: &e" + String.format("%.2f", r.getChance()) + "%"));
                lore.add(ChatUtil.color("&aLPM: &7+1% | &2SHIFT+LPM: &7+10%"));
                lore.add(ChatUtil.color("&cPPM: &7-1% | &4SHIFT+PPM: &7-10%"));
                lore.add(ChatUtil.color("&4Klawisz Q (Drop): &cUsun przedmiot ze skrzynki"));
                meta.setLore(lore);
                is.setItemMeta(meta);
            }
            inventory.setItem(i, is);
        }

        ItemStack glass = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta gm = glass.getItemMeta();
        if (gm != null) {
            gm.setDisplayName(ChatUtil.color("&7"));
            glass.setItemMeta(gm);
        }
        for (int s = 45; s < 54; s++) {
            inventory.setItem(s, glass);
        }

        ItemStack addInfo = new ItemStack(Material.EMERALD);
        ItemMeta aim = addInfo.getItemMeta();
        if (aim != null) {
            aim.setDisplayName(ChatUtil.color("&a&lDODAJ PRZEDMIOT"));
            aim.setLore(ChatUtil.color(Arrays.asList(
                    "&7Aby dodac przedmiot, kliknij nim w puste",
                    "&7pole u gory (sloty 0-44)."
            )));
            addInfo.setItemMeta(aim);
        }
        inventory.setItem(49, addInfo);
    }

    public void handleClick(Player player, int slot, ClickType clickType, ItemStack cursor) {
        if (slot >= 45) return;
        List<CaseReward> rewards = crate.getRewards();
        if (slot < rewards.size()) {
            CaseReward reward = rewards.get(slot);
            if (clickType == ClickType.DROP || clickType == ClickType.CONTROL_DROP) {
                rewards.remove(slot);
                plugin.getCaseManager().save();
                refresh();
                player.sendMessage(ChatUtil.prefixed("&cUsunieto nagrode ze skrzynki."));
                return;
            }

            double delta = 0;
            if (clickType == ClickType.LEFT) delta = 1.0;
            else if (clickType == ClickType.SHIFT_LEFT) delta = 10.0;
            else if (clickType == ClickType.RIGHT) delta = -1.0;
            else if (clickType == ClickType.SHIFT_RIGHT) delta = -10.0;

            if (delta != 0) {
                double newChance = Math.max(0.1, reward.getChance() + delta);
                reward.setChance(newChance);
                plugin.getCaseManager().save();
                refresh();
            }
        } else {
            if (cursor != null && cursor.getType() != Material.AIR) {
                rewards.add(new CaseReward(cursor.clone(), 10.0));
                plugin.getCaseManager().save();
                refresh();
                player.sendMessage(ChatUtil.prefixed("&aDodano przedmiot do skrzynki z szansa 10%!"));
            }
        }
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
