package pl.hypecode.caseplugin.listener;

import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.gui.CaseAnimationGui;
import pl.hypecode.caseplugin.gui.CaseEditorGui;
import pl.hypecode.caseplugin.gui.CasePreviewGui;
import pl.hypecode.caseplugin.gui.MassOpeningGui;
import pl.hypecode.caseplugin.model.CaseModel;
import pl.hypecode.caseplugin.model.CaseReward;
import pl.hypecode.caseplugin.util.ChatUtil;

public class InventoryListener implements Listener {
    private final HypeCasePlugin plugin;

    public InventoryListener(HypeCasePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        InventoryHolder holder = event.getInventory().getHolder();

        if (holder instanceof CasePreviewGui gui) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            CaseModel crate = gui.getCrate();

            if (slot == 46 || slot == 47) {
                // Otwórz z animacją
                if (!plugin.getKeyManager().removeKeys(player, crate.getId(), 1)) {
                    player.sendMessage(ChatUtil.prefixed("&cNie posiadasz klucza do tej skrzynki!"));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    return;
                }
                new CaseAnimationGui(plugin, crate, player).start();
            } else if (slot == 49) {
                // Otwarcie masowe
                player.openInventory(new MassOpeningGui(plugin, crate, player).getInventory());
            } else if (slot == 51 || slot == 52) {
                // Otwórz bez animacji
                if (!plugin.getKeyManager().removeKeys(player, crate.getId(), 1)) {
                    player.sendMessage(ChatUtil.prefixed("&cNie posiadasz klucza do tej skrzynki!"));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
                    return;
                }
                CaseReward won = crate.rollReward();
                if (won != null) {
                    ItemStack is = won.getItem();
                    player.getInventory().addItem(is.clone()).values().forEach(rest ->
                            player.getWorld().dropItemNaturally(player.getLocation(), rest));
                    String name = is.hasItemMeta() && is.getItemMeta().hasDisplayName()
                            ? is.getItemMeta().getDisplayName() : is.getType().name();
                    player.sendMessage(ChatUtil.prefixed("&a&lSUKCES! &7Wylosowano: &e" + name + " &7x&f" + is.getAmount()));
                    player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                }
            }
        } else if (holder instanceof CaseAnimationGui) {
            event.setCancelled(true);
        } else if (holder instanceof MassOpeningGui massGui) {
            event.setCancelled(true);
            massGui.handleClick(player, event.getRawSlot());
        } else if (holder instanceof CaseEditorGui editorGui) {
            if (event.getRawSlot() < 54) {
                event.setCancelled(true);
                editorGui.handleClick(player, event.getRawSlot(), event.getClick(), event.getCursor());
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof CasePreviewGui || holder instanceof CaseAnimationGui
                || holder instanceof MassOpeningGui || holder instanceof CaseEditorGui) {
            event.setCancelled(true);
        }
    }
}
