package pl.dawio.hypecodeanarchiacustomitems;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.*;

public final class CustomItemManager {
    private final HypecodeAnarchiaCustomItems plugin;
    private final NamespacedKey itemKey;
    private final Map<String, YamlConfiguration> itemConfigs = new LinkedHashMap<>();

    public CustomItemManager(HypecodeAnarchiaCustomItems plugin) {
        this.plugin = plugin;
        this.itemKey = new NamespacedKey(plugin, "custom_item_id");
        loadItems();
    }

    public void loadItems() {
        itemConfigs.clear();
        File itemsDir = new File(plugin.getDataFolder(), "items");
        if (!itemsDir.exists()) {
            itemsDir.mkdirs();
        }
        File[] files = itemsDir.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files != null) {
            for (File file : files) {
                String id = file.getName().substring(0, file.getName().length() - 4);
                YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
                itemConfigs.put(id.toLowerCase(Locale.ROOT), config);
            }
        }
    }

    public List<String> getItemIds() {
        return new ArrayList<>(itemConfigs.keySet());
    }

    public ConfigurationSection getItemConfig(String itemId) {
        YamlConfiguration yaml = itemConfigs.get(itemId.toLowerCase(Locale.ROOT));
        if (yaml == null) return null;
        if (yaml.contains(itemId)) {
            return yaml.getConfigurationSection(itemId);
        }
        for (String key : yaml.getKeys(false)) {
            return yaml.getConfigurationSection(key);
        }
        return null;
    }

    public String getId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
    }

    public ItemStack create(String itemId) {
        ConfigurationSection sec = getItemConfig(itemId);
        if (sec == null) return null;

        String matName = sec.getString("material", "STONE");
        Material mat = material(matName, "STONE");
        ItemStack stack = new ItemStack(mat);

        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;

        String name = sec.getString("name");
        if (name != null) {
            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
        }

        List<String> rawLore = sec.getStringList("lore");
        if (!rawLore.isEmpty()) {
            List<String> lore = new ArrayList<>();
            for (String line : rawLore) {
                lore.add(ChatColor.translateAlternateColorCodes('&', line));
            }
            meta.setLore(lore);
        }

        int customModelData = sec.getInt("customModelData", 0);
        if (customModelData > 0) {
            meta.setCustomModelData(customModelData);
        }

        if (sec.getBoolean("unbreakable", false)) {
            meta.setUnbreakable(true);
        }

        List<String> flags = sec.getStringList("flags");
        for (String flag : flags) {
            try {
                meta.addItemFlags(ItemFlag.valueOf(flag));
            } catch (IllegalArgumentException ignored) {}
        }

        List<String> enchants = sec.getStringList("enchantments");
        for (String ench : enchants) {
            String[] parts = ench.split(":");
            if (parts.length == 2) {
                try {
                    Enchantment e = Enchantment.getByName(parts[0].toUpperCase(Locale.ROOT));
                    if (e == null) {
                        try {
                            e = org.bukkit.Registry.ENCHANTMENT.get(NamespacedKey.minecraft(parts[0].toLowerCase(Locale.ROOT)));
                        } catch (Throwable ignored) {}
                    }
                    int level = Integer.parseInt(parts[1]);
                    if (e != null) {
                        meta.addEnchant(e, level, true);
                    }
                } catch (Exception ignored) {}
            }
        }

        if (meta instanceof SkullMeta skullMeta && sec.contains("value")) {
            String textureValue = sec.getString("value");
            if (textureValue != null && !textureValue.isEmpty()) {
                PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID());
                profile.setProperty(new ProfileProperty("textures", textureValue));
                skullMeta.setPlayerProfile(profile);
            }
        }

        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, itemId.toLowerCase(Locale.ROOT));
        stack.setItemMeta(meta);
        return stack;
    }

    public ItemStack createPlain(String matName, String name, List<String> lore) {
        Material mat = material(matName, "STONE");
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (name != null) {
                meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
            }
            if (lore != null && !lore.isEmpty()) {
                List<String> colored = new ArrayList<>();
                for (String line : lore) {
                    colored.add(ChatColor.translateAlternateColorCodes('&', line));
                }
                meta.setLore(colored);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public Material material(String name, String fallback) {
        try {
            Material mat = Material.matchMaterial(name);
            if (mat != null) return mat;
        } catch (Exception ignored) {}
        try {
            return Material.valueOf(fallback);
        } catch (Exception ignored) {
            return Material.STONE;
        }
    }

    public void openMenu(Player player, int page) {
        List<String> ids = getItemIds();
        int size = 54;
        int itemsPerPage = 45;
        int maxPages = Math.max(1, (int) Math.ceil((double) ids.size() / itemsPerPage));
        int currentPage = Math.max(0, Math.min(page, maxPages - 1));

        String title = ChatColor.translateAlternateColorCodes('&', "&8⚡ &6Customowe Przedmioty &8(" + (currentPage + 1) + "/" + maxPages + ")");
        CustomItemsMenuHolder holder = new CustomItemsMenuHolder(currentPage);
        org.bukkit.inventory.Inventory inv = Bukkit.createInventory(holder, size, title);

        ItemStack filler = createPlain("GRAY_STAINED_GLASS_PANE", " ", Collections.emptyList());
        for (int i = 0; i < size; i++) {
            inv.setItem(i, filler);
        }

        int start = currentPage * itemsPerPage;
        for (int i = 0; i < itemsPerPage && (start + i) < ids.size(); i++) {
            String id = ids.get(start + i);
            ItemStack it = create(id);
            if (it != null) {
                inv.setItem(i, it);
            }
        }

        if (currentPage > 0) {
            inv.setItem(45, createPlain("ARROW", "&e← Poprzednia strona", Collections.emptyList()));
        }
        inv.setItem(49, createPlain("BARRIER", "&cZamknij", Collections.emptyList()));
        if (currentPage < maxPages - 1) {
            inv.setItem(53, createPlain("ARROW", "&eNastępna strona →", Collections.emptyList()));
        }

        player.openInventory(inv);
    }
}
