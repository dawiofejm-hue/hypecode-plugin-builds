package com.kodari.deathdroploot.listeners;

import com.kodari.deathdroploot.DeathDropLootPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
        List<ItemStack> drops = event.getDrops();
        drops.clear(); // Clear default drops to handle them manually

        Player killer = player.getKiller();

        List<ItemStack> configuredItems = plugin.getConfiguredPlayerItems().getOrDefault(player.getUniqueId(), new ArrayList<>());
        List<ItemStack> itemsToKeep = new ArrayList<>();

        if (configuredItems.size() >= 2) {
            // Randomly select 2 items from the configured list
            List<ItemStack> shuffeledConfiguredItems = new ArrayList<>(configuredItems);
            Collections.shuffle(shuffeledConfiguredItems, random);
            itemsToKeep.add(shuffeledConfiguredItems.get(0).clone());
            itemsToKeep.add(shuffeledConfiguredItems.get(1).clone());
        } else if (configuredItems.size() == 1) {
            // If only one item is configured, keep that one
            itemsToKeep.add(configuredItems.get(0).clone());
        }

        // Store items to be returned upon respawn
        if (!itemsToKeep.isEmpty()) {
            itemsToReturn.put(player.getUniqueId(), itemsToKeep);
        }

        // Get all items from player's inventory and armor
        List<ItemStack> playerInventoryItems = new ArrayList<>();
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && !item.getType().isAir()) {
                playerInventoryItems.add(item.clone());
            }
        }
        for (ItemStack item : player.getInventory().getArmorContents()) {
            if (item != null && !item.getType().isAir()) {
                playerInventoryItems.add(item.clone());
            }
        }
        
        // Remove the items to keep from the player's inventory list before giving the rest to killer
        List<ItemStack> itemsForKiller = new ArrayList<>();
        for (ItemStack invItem : playerInventoryItems) {
            boolean wasKept = false;
            for (ItemStack keptItem : itemsToKeep) {
                if (invItem.isSimilar(keptItem)) {
                    if (keptItem.getAmount() > 0) { // If the kept item still needs to be 'removed' from drops
                        int amountToKeep = Math.min(invItem.getAmount(), keptItem.getAmount());
                        keptItem.setAmount(keptItem.getAmount() - amountToKeep); // 'consume' the kept item from its count
                        invItem.setAmount(invItem.getAmount() - amountToKeep); // reduce the inventory item count
                    }
                    if (invItem.getAmount() == 0) {
                        wasKept = true;
                        break;
                    }
                }
            }
            if (!wasKept && invItem.getAmount() > 0) {
                itemsForKiller.add(invItem);
            }
        }

        // Give remaining items to the killer directly into their inventory
        if (killer != null) {
            for (ItemStack item : itemsForKiller) {
                if (item != null && !item.getType().isAir()) {
                    killer.getInventory().addItem(item).values().forEach(remaining -> {
                        killer.getWorld().dropItemNaturally(killer.getLocation(), remaining);
                    });
                }
            }
            killer.sendMessage(Component.text("Otrzymałeś przedmioty od ", NamedTextColor.GOLD)
                    .append(player.displayName().color(NamedTextColor.YELLOW))
                    .append(Component.text("!"))
            );
        }

        // Clear player's inventory (to prevent them from keeping items)
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        event.setKeepInventory(false); // Make sure inventory is cleared
        event.setShouldDropExperience(true); // Default behavior for experience
        event.setShouldPlayDeathSound(true); // Default behavior for sound

        // Schedule returning items after respawn
        new BukkitRunnable() {
            @Override
            public void run() {
                // Check if player is online and items are pending
                if (player.isOnline()) {
                    List<ItemStack> returnedItems = itemsToReturn.remove(player.getUniqueId());
                    if (returnedItems != null && !returnedItems.isEmpty()) {
                        // Attempt to place items in hotbar slots 1 and 2 (indices 0 and 1)
                        if (returnedItems.size() > 0 && returnedItems.get(0) != null) {
                            player.getInventory().setItem(0, returnedItems.get(0));
                        }
                        if (returnedItems.size() > 1 && returnedItems.get(1) != null) {
                            player.getInventory().setItem(1, returnedItems.get(1));
                        }

                        player.sendMessage(Component.text("Twoje losowe przedmioty zostały zwrócone do hotbara!", NamedTextColor.GREEN));
                    }
                }
            }
        }.runTaskLater(plugin, 1L); // Run 1 tick after death to ensure player respawned
    }
}
