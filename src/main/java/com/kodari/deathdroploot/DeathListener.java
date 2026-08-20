package com.kodari.deathdroploot;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class DeathListener implements Listener {

    private final DeathDropLootPlugin plugin;
    private final Random random = new Random();
    // Store items to be returned to the player after respawn
    private final ConcurrentHashMap<UUID, List<ItemStack>> itemsToReturn = new ConcurrentHashMap<>();

    public DeathListener(DeathDropLootPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> drops = event.getDrops(); // This is the list of items that will drop on the ground
        List<ItemStack> playerItems = new ArrayList<>();

        // Collect all items from the player's inventory and armor slots
        for (ItemStack item : inventory.getContents()) {
            if (item != null && !item.getType().isAir()) {
                playerItems.add(item.clone());
            }
        }
        for (ItemStack item : inventory.getArmorContents()) {
            if (item != null && !item.getType().isAir()) {
                playerItems.add(item.clone());
            }
        }

        // If the player has 2 or more items, select two random ones to keep
        if (playerItems.size() >= 2) {
            List<ItemStack> keptItems = new ArrayList<>();

            // Select the first random item
            int randomIndex1 = random.nextInt(playerItems.size());
            keptItems.add(playerItems.remove(randomIndex1));

            // Select the second random item from the remaining items
            int randomIndex2 = random.nextInt(playerItems.size());
            keptItems.add(playerItems.remove(randomIndex2));

            // Store the kept items to be returned upon respawn
            itemsToReturn.put(player.getUniqueId(), keptItems);

            // Remove the kept items from the dropped items list
            // This logic is a bit tricky: we need to find and remove the *exact* items (or equivalents)
            // from the event.getDrops() list. Since ItemStacks can stack, we'll iterate and subtract.
            for (ItemStack keptItem : keptItems) {
                for (int i = 0; i < drops.size(); i++) {
                    ItemStack dropItem = drops.get(i);
                    if (dropItem != null && dropItem.isSimilar(keptItem)) {
                        if (dropItem.getAmount() > keptItem.getAmount()) {
                            dropItem.setAmount(dropItem.getAmount() - keptItem.getAmount());
                            keptItem.setAmount(0);
                            break; // Kept item fully handled
                        } else {
                            keptItem.setAmount(keptItem.getAmount() - dropItem.getAmount());
                            drops.remove(i);
                            i--; // Adjust index after removal
                            if (keptItem.getAmount() == 0) {
                                break; // Kept item fully handled
                            }
                        }
                    }
                }
            }
        } else if (!playerItems.isEmpty()) {
            // If player has 1 item, keep that one
            itemsToReturn.put(player.getUniqueId(), new ArrayList<>(playerItems));

            // Remove the single kept item from the drops list
            for (ItemStack keptItem : playerItems) {
                for (int i = 0; i < drops.size(); i++) {
                    ItemStack dropItem = drops.get(i);
                    if (dropItem != null && dropItem.isSimilar(keptItem)) {
                        if (dropItem.getAmount() > keptItem.getAmount()) {
                            dropItem.setAmount(dropItem.getAmount() - keptItem.getAmount());
                            break;
                        } else {
                            keptItem.setAmount(keptItem.getAmount() - dropItem.getAmount());
                            drops.remove(i);
                            i--;
                            if (keptItem.getAmount() == 0) {
                                break;
                            }
                        }
                    }
                }
            }
        }

        // The event.getDrops() list now contains only items that will actually drop.
        // The remaining items from the player's inventory will drop for the killer.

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
                                if (player.getInventory().addItem(item).size() > 0) {
                                    player.getWorld().dropItemNaturally(player.getLocation(), item);
                                    player.sendMessage("§aTwoje " + item.getAmount() + " " + item.getType().name().toLowerCase().replace("_", " ") + " zostały zwrócone przy Tobie (ekwipunek pełny).");
                                } else {
                                    player.sendMessage("§aTwoje " + item.getAmount() + " " + item.getType().name().toLowerCase().replace("_", " ") + " zostały zwrócone do ekwipunku.");
                                }
                            }
                        }
                        player.sendMessage("§aZwrócono Ci 2 losowe przedmioty z ekwipunku.");
                    }
                }
            }
        }.runTaskLater(plugin, 1L); // Run 1 tick after death to ensure player respawned
    }
}
