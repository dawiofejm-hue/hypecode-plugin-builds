package pl.dawio.hypecodeanarchiacustomitems;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;

public final class CustomItemsListener implements Listener {
    private final HypecodeAnarchiaCustomItems plugin;
    private final CustomItemManager itemManager;
    private final RegionManager regionManager;

    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private BukkitTask crownTask;

    public CustomItemsListener(HypecodeAnarchiaCustomItems plugin, CustomItemManager itemManager, RegionManager regionManager) {
        this.plugin = plugin;
        this.itemManager = itemManager;
        this.regionManager = regionManager;
    }

    public void startTasks() {
        stopTasks();
        // Zadanie nakladajace efekty Korony Anarchii na graczy noszacych ja na glowie
        crownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                ItemStack helmet = player.getInventory().getHelmet();
                String id = itemManager.getId(helmet);
                if (id != null && (id.equals("koronaanarchii") || id.equals("koronaanarchi"))) {
                    if (regionManager.isBlocked(player.getLocation(), id)) {
                        continue;
                    }
                    applyCrownEffects(player);
                }
            }
        }, 20L, 20L);
    }

    private void applyCrownEffects(Player player) {
        // Szybkosc II (amplifier 1)
        PotionEffectType speed = resolvePotionEffectType("SPEED");
        if (speed != null) {
            player.addPotionEffect(new PotionEffect(speed, 50, 1, false, false, true));
        }

        // Odpornosc na ogien I (amplifier 0)
        PotionEffectType fireRes = resolvePotionEffectType("FIRE_RESISTANCE");
        if (fireRes != null) {
            player.addPotionEffect(new PotionEffect(fireRes, 50, 0, false, false, true));
        }

        // Sila II (amplifier 1)
        PotionEffectType strength = resolvePotionEffectType("STRENGTH", "INCREASE_DAMAGE");
        if (strength != null) {
            player.addPotionEffect(new PotionEffect(strength, 50, 1, false, false, true));
        }

        // Odpornosc III (amplifier 2)
        PotionEffectType resistance = resolvePotionEffectType("RESISTANCE", "DAMAGE_RESISTANCE");
        if (resistance != null) {
            player.addPotionEffect(new PotionEffect(resistance, 50, 2, false, false, true));
        }

        // Szczescie I (amplifier 0)
        PotionEffectType luck = resolvePotionEffectType("LUCK");
        if (luck != null) {
            player.addPotionEffect(new PotionEffect(luck, 50, 0, false, false, true));
        }
    }

    private PotionEffectType resolvePotionEffectType(String... names) {
        for (String name : names) {
            PotionEffectType type = PotionEffectType.getByName(name);
            if (type != null) return type;
            try {
                type = org.bukkit.Registry.POTION_EFFECT_TYPE.get(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT)));
                if (type != null) return type;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    public void stopTasks() {
        if (crownTask != null) {
            crownTask.cancel();
            crownTask = null;
        }
    }

    private boolean checkCooldown(Player player, String itemId, int seconds) {
        if (seconds <= 0) return true;
        Map<String, Long> map = cooldowns.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());
        long now = System.currentTimeMillis();
        long expire = map.getOrDefault(itemId, 0L);
        if (now < expire) {
            long left = Math.max(1, (expire - now) / 1000);
            plugin.getMessages().send(player, "region.cooldown", "time", String.valueOf(left));
            return false;
        }
        map.put(itemId, now + (seconds * 1000L));
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        String id = itemManager.getId(item);
        if (id == null) return;

        Player player = event.getPlayer();
        if (regionManager.isBlocked(player.getLocation(), id)) {
            event.setCancelled(true);
            plugin.getMessages().send(player, "region.blocked-usage");
            return;
        }

        ConfigurationSection sec = itemManager.getItemConfig(id);
        int cd = sec != null ? sec.getInt("cooldown", 0) : 0;

        if (id.equals("krewwampira")) {
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                if (!checkCooldown(player, id, cd)) {
                    event.setCancelled(true);
                    return;
                }
                event.setCancelled(true);
                double maxHp = player.getAttribute(Attribute.MAX_HEALTH) != null ?
                        player.getAttribute(Attribute.MAX_HEALTH).getValue() : 20.0;
                player.setHealth(maxHp);
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_BURP, 1.0f, 1.0f);
                player.getWorld().spawnParticle(Particle.HEART, player.getLocation().add(0, 1.5, 0), 10, 0.4, 0.4, 0.4);
                consumeItem(player, item);
            }
        } else if (id.equals("magicznycukierek")) {
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                if (!checkCooldown(player, id, cd)) {
                    event.setCancelled(true);
                    return;
                }
                event.setCancelled(true);
                PotionEffectType speed = resolvePotionEffectType("SPEED");
                if (speed != null) {
                    player.addPotionEffect(new PotionEffect(speed, 100, 4, false, true));
                }
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.6f, 1.2f);
                consumeItem(player, item);
            }
        } else if (id.equals("piernik")) {
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                if (!checkCooldown(player, id, cd)) {
                    event.setCancelled(true);
                    return;
                }
                event.setCancelled(true);
                PotionEffectType haste = resolvePotionEffectType("HASTE", "FAST_DIGGING");
                if (haste != null) {
                    player.addPotionEffect(new PotionEffect(haste, 200, 9, false, true));
                }
                player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EAT, 1.0f, 1.0f);
                consumeItem(player, item);
            }
        } else if (id.equals("smoczymiecz")) {
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                if (!checkCooldown(player, id, cd)) {
                    event.setCancelled(true);
                    return;
                }
                event.setCancelled(true);
                player.launchProjectile(EnderPearl.class);
                player.playSound(player.getLocation(), Sound.ENTITY_ENDER_PEARL_THROW, 1.0f, 1.0f);
            }
        } else if (id.equals("nieskonczonafajerwerka")) {
            if (player.isGliding()) {
                if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                    event.setCancelled(true);
                    Vector boost = player.getLocation().getDirection().multiply(1.6);
                    player.setVelocity(boost);
                    player.playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.0f, 1.0f);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        String id = itemManager.getId(item);
        if (id == null) return;

        if (id.equals("wedkasurferka")) {
            ConfigurationSection sec = itemManager.getItemConfig(id);
            int cd = sec != null ? sec.getInt("cooldown", 15) : 15;
            if (event.getState() == PlayerFishEvent.State.REEL_IN || event.getState() == PlayerFishEvent.State.IN_GROUND || event.getState() == PlayerFishEvent.State.CAUGHT_ENTITY) {
                if (!checkCooldown(player, id, cd)) {
                    return;
                }
                Location hookLoc = event.getHook().getLocation();
                Vector dir = hookLoc.toVector().subtract(player.getLocation().toVector()).normalize();
                dir.multiply(2.5).setY(0.9);
                player.setVelocity(dir);
                player.playSound(player.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1.0f, 1.2f);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof Player target)) return;

        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        String id = itemManager.getId(weapon);

        if (id != null) {
            if (regionManager.isBlocked(attacker.getLocation(), id) || regionManager.isBlocked(target.getLocation(), id)) {
                event.setCancelled(true);
                plugin.getMessages().send(attacker, "region.blocked-usage");
                return;
            }

            ConfigurationSection sec = itemManager.getItemConfig(id);
            int cd = sec != null ? sec.getInt("cooldown", 0) : 0;

            if (id.equals("zatrutyolowek")) {
                PotionEffectType poison = resolvePotionEffectType("POISON");
                PotionEffectType weakness = resolvePotionEffectType("WEAKNESS");
                if (poison != null) target.addPotionEffect(new PotionEffect(poison, 30 * 20, 1));
                if (weakness != null) target.addPotionEffect(new PotionEffect(weakness, 30 * 20, 1));
                target.playSound(target.getLocation(), Sound.ENTITY_SPLASH_POTION_BREAK, 1.0f, 0.8f);
            } else if (id.equals("zlamaneserce")) {
                if (checkCooldown(attacker, id, cd)) {
                    PotionEffectType slowFall = resolvePotionEffectType("SLOW_FALLING");
                    PotionEffectType slowness = resolvePotionEffectType("SLOWNESS", "SLOW");
                    if (slowFall != null) target.addPotionEffect(new PotionEffect(slowFall, 200, 1));
                    if (slowness != null) target.addPotionEffect(new PotionEffect(slowness, 200, 1));
                    target.playSound(target.getLocation(), Sound.BLOCK_GLASS_BREAK, 1.0f, 1.5f);
                }
            } else if (id.equals("kostkarubika")) {
                if (checkCooldown(attacker, id, cd)) {
                    ItemStack[] contents = target.getInventory().getContents();
                    List<ItemStack> list = new ArrayList<>(Arrays.asList(contents));
                    Collections.shuffle(list);
                    target.getInventory().setContents(list.toArray(new ItemStack[0]));
                    target.playSound(target.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0f, 1.0f);
                }
            }
        }

        ItemStack offhand = target.getInventory().getItemInOffHand();
        String offhandId = itemManager.getId(offhand);
        if ("piekielnatarcza".equals(offhandId) && target.isBlocking()) {
            if (Math.random() * 100.0 < 25.0) {
                attacker.damage(event.getDamage() * 0.5, target);
                target.playSound(target.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1.0f, 1.5f);
            }
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        if (event.getHitEntity() instanceof Player hitPlayer && event.getEntity().getShooter() instanceof Player shooter) {
            if (event.getEntity() instanceof Arrow) {
                ItemStack bow = shooter.getInventory().getItemInMainHand();
                String id = itemManager.getId(bow);
                if ("lukkupidyna".equals(id)) {
                    if (Math.random() * 100.0 < 30.0) {
                        PotionEffectType blind = resolvePotionEffectType("BLINDNESS");
                        if (blind != null) {
                            hitPlayer.addPotionEffect(new PotionEffect(blind, 100, 0));
                        }
                    }
                }
            } else if (event.getEntity() instanceof Snowball) {
                PotionEffectType slowness = resolvePotionEffectType("SLOWNESS", "SLOW");
                if (slowness != null) {
                    hitPlayer.addPotionEffect(new PotionEffect(slowness, 100, 1));
                }
            }
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player dead = event.getEntity();
        Player killer = dead.getKiller();
        if (killer != null) {
            for (ItemStack it : killer.getInventory().getContents()) {
                if ("sakiewkadropu".equals(itemManager.getId(it))) {
                    break;
                }
            }
        }
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof CustomItemsMenuHolder holder) {
            event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player) {
                int slot = event.getRawSlot();
                if (slot == 45) {
                    itemManager.openMenu(player, holder.getPage() - 1);
                } else if (slot == 49) {
                    player.closeInventory();
                } else if (slot == 53) {
                    itemManager.openMenu(player, holder.getPage() + 1);
                } else if (slot >= 0 && slot < 45) {
                    ItemStack clicked = event.getCurrentItem();
                    if (clicked != null && clicked.getType() != org.bukkit.Material.AIR) {
                        player.getInventory().addItem(clicked.clone());
                    }
                }
            }
        }
    }

    private void consumeItem(Player player, ItemStack item) {
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        if (item.getAmount() > 1) {
            item.setAmount(item.getAmount() - 1);
        } else {
            player.getInventory().setItemInMainHand(null);
        }
    }
}
