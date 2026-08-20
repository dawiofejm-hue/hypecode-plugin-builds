package com.kodari.deathdroploot.listeners;

import com.kodari.deathdroploot.DeathDropLootPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class DeathListener implements Listener {

    private final DeathDropLootPlugin plugin;
    private final Random random = new Random();
    private final ConcurrentHashMap<UUID, List<ItemStack>> itemsToReturn = new ConcurrentHashMap<>();

    public DeathListener(DeathDropLootPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        PlayerInventory playerInventory = player.getInventory();
        Player killer = player.getKiller();

        // Clear default drops
        event.getDrops().clear();

        List<ItemStack> configuredItems = plugin.getConfiguredPlayerItems().getOrDefault(player.getUniqueId(), new ArrayList<>());
        List<ItemStack> itemsToKeep = new ArrayList<>();

        if (configuredItems.size() >= 2) {
            // Randomly select 2 items from the configured list
            List<ItemStack> shuffledConfiguredItems = new ArrayList<>(configuredItems);
            Collections.shuffle(shuffledConfiguredItems, random);
            itemsToKeep.add(shuffledConfiguredItems.get(0).clone());
            itemsToKeep.add(shuffledConfiguredItems.get(1).clone());
        } else if (configuredItems.size() == 1) {
            // If only one item is configured, keep that one
            itemsToKeep.add(configuredItems.get(0).clone());
        }

        // Store items to be returned upon respawn
        if (!itemsToKeep.isEmpty()) {
            itemsToReturn.put(player.getUniqueId(), itemsToKeep);
        }

        // Collect all items from player's inventory and armor
        List<ItemStack> allPlayerItems = new ArrayList<>();
        for (ItemStack item : playerInventory.getContents()) {
            if (item != null && !item.getType().isAir()) {
                allPlayerItems.add(item.clone());
            }
        }
        for (ItemStack item : playerInventory.getArmorContents()) {
            if (item != null && !item.getType().isAir()) {
                allPlayerItems.add(item.clone());
            }
        }

        // Determine which items go to killer
        List<ItemStack> itemsForKiller = new ArrayList<>();
        List<ItemStack> itemsNotKept = new ArrayList<>(allPlayerItems); // Start with all items

        // Remove the items to be kept from the list of items going to the killer
        // This is a bit complex due to item stacking and similarity.
        for (ItemStack keptItem : itemsToKeep) {
            for (int i = 0; i < itemsNotKept.size(); i++) {
                ItemStack currentItem = itemsNotKept.get(i);
                if (currentItem != null && currentItem.isSimilar(keptItem)) {
                    if (currentItem.getAmount() > keptItem.getAmount()) {
                        currentItem.setAmount(currentItem.getAmount() - keptItem.getAmount());
                        keptItem.setAmount(0);
                        break; // Kept item fully 'accounted for'
                    } else { // currentItem.getAmount() <= keptItem.getAmount()
                        keptItem.setAmount(keptItem.getAmount() - currentItem.getAmount());
                        itemsNotKept.remove(i);
                        i--; // Adjust index as an item was removed
                        if (keptItem.getAmount() == 0) {
                            break; // Kept item fully 'accounted for'
                        }
                    }
                }
            }
        }
        
        // Any remaining items in itemsNotKept now go to the killer
        itemsForKiller.addAll(itemsNotKept);

        // Give remaining items to the killer directly into their inventory
        if (killer != null) {
            for (ItemStack item : itemsForKiller) {
                if (item != null && !item.getType().isAir()) {
                    Map<Integer, ItemStack> remaining = killer.getInventory().addItem(item);
                    remaining.values().forEach(r -> {
                        killer.getWorld().dropItemNaturally(killer.getLocation(), r);
                    });
                }
            }
            killer.sendMessage(Component.text("Otrzymałeś przedmioty od " + player.getName() + ".", NamedTextColor.GREEN));
        }

        // Schedule returning items after respawn (player is no longer dead)
        new BukkitRunnable() {
            @Override
            public void run() {
                if (player.isOnline()) {
                    List<ItemStack> returnedItems = itemsToReturn.remove(player.getUniqueId());
                    if (returnedItems != null && !returnedItems.isEmpty()) {
                        for (ItemStack item : returnedItems) {
                            if (item != null) {
                                // Try to add to inventory, if full, drop at player's location
                                Map<Integer, ItemStack> remaining = player.getInventory().addItem(item);
                                if (!remaining.isEmpty()) {
                                    remaining.values().forEach(r -> player.getWorld().dropItemNaturally(player.getLocation(), r));
                                    player.sendMessage(Component.text("§aTwoje " + item.getAmount() + " " + item.getType().name().toLowerCase().replace("_", " ") + " zostały zwrócone przy Tobie (ekwipunek pełny).", NamedTextColor.GREEN));
                                } else {
                                    player.sendMessage(Component.text("§aTwoje " + item.getAmount() + " " + item.getType().name().toLowerCase().replace("_", " ") + " zostały zwrócone do ekwipunku.", NamedTextColor.GREEN));
                                }
                            }
                        }
                        player.sendMessage(Component.text("§aZwrócono Ci " + itemsToKeep.size() + " losowe przedmioty z ekwipunku.", NamedTextColor.GREEN));
                    }
                }
            }
        }.runTaskLater(plugin, 1L); // Run 1 tick after death to ensure player respawned
    }
}
