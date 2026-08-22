package pl.hypecode.caseplugin.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.model.CaseModel;
import pl.hypecode.caseplugin.model.CaseReward;
import pl.hypecode.caseplugin.util.ChatUtil;

import java.util.ArrayList;
import java.util.List;

public class CaseAnimationGui implements InventoryHolder {
    private final HypeCasePlugin plugin;
    private final CaseModel crate;
    private final Player player;
    private final Inventory inventory;
    private final List<ItemStack> rollItems = new ArrayList<>();
    private int step = 0;
    private boolean finished = false;

    public CaseAnimationGui(HypeCasePlugin plugin, CaseModel crate, Player player) {
        this.plugin = plugin;
        this.crate = crate;
        this.player = player;
        this.inventory = Bukkit.createInventory(this, 27, ChatUtil.color("&8Losowanie: &e" + crate.getDisplayName()));

        for (int i = 0; i < 40; i++) {
            CaseReward r = crate.rollReward();
            rollItems.add(r != null ? r.getItem() : new ItemStack(Material.DIRT));
        }
        setupBorder();
    }

    private void setupBorder() {
        ItemStack glass = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta gm = glass.getItemMeta();
        if (gm != null) {
            gm.setDisplayName(ChatUtil.color("&7"));
            glass.setItemMeta(gm);
        }
        for (int i = 0; i < 27; i++) {
            if (i < 9 || i >= 18) {
                inventory.setItem(i, glass);
            }
        }

        ItemStack hopper = new ItemStack(Material.HOPPER);
        ItemMeta hm = hopper.getItemMeta();
        if (hm != null) {
            hm.setDisplayName(ChatUtil.color("&e&lTUTAJ WYPADNIE DROP"));
            hopper.setItemMeta(hm);
        }
        inventory.setItem(4, hopper);

        ItemStack arrow = new ItemStack(Material.SPECTRAL_ARROW);
        ItemMeta am = arrow.getItemMeta();
        if (am != null) {
            am.setDisplayName(ChatUtil.color("&e&lTWÓJ DROP"));
            arrow.setItemMeta(am);
        }
        inventory.setItem(22, arrow);
    }

    public void start() {
        player.openInventory(inventory);
        new BukkitRunnable() {
            int ticks = 0;
            int delay = 2;
            int totalSteps = 30;

            @Override
            public void run() {
                if (!player.isOnline() || !player.getOpenInventory().getTopInventory().equals(inventory)) {
                    cancel();
                    return;
                }

                if (ticks % delay == 0) {
                    step++;
                    for (int slot = 9; slot <= 17; slot++) {
                        int itemIdx = (step + (slot - 9)) % rollItems.size();
                        inventory.setItem(slot, rollItems.get(itemIdx));
                    }
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 1.4f);

                    if (step > 15) delay = 3;
                    if (step > 22) delay = 4;
                    if (step > 26) delay = 6;

                    if (step >= totalSteps) {
                        finished = true;
                        cancel();
                        ItemStack winning = inventory.getItem(13);
                        if (winning != null) {
                            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                            player.giveExp(1);
                            player.getInventory().addItem(winning.clone()).values().forEach(rest -> 
                                    player.getWorld().dropItemNaturally(player.getLocation(), rest));
                            
                            String itemName = winning.hasItemMeta() && winning.getItemMeta().hasDisplayName()
                                    ? winning.getItemMeta().getDisplayName()
                                    : winning.getType().name();
                            player.sendMessage(ChatUtil.prefixed("&a&lSUKCES! &7Wylosowano: &e" + itemName + " &7x&f" + winning.getAmount()));
                        }
                    }
                }
                ticks++;
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    public boolean isFinished() {
        return finished;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
