package pl.dawio.hypecodeanarchiacustomitems;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class RegionManager {
    private static final int REGIONS_PER_PAGE = 45;

    private final HypecodeAnarchiaCustomItems plugin;
    private final CustomItemManager itemManager;
    private final File file;
    private final NamespacedKey wandKey;
    private final Map<String, Region> regions = new LinkedHashMap<>();
    private final Map<String, Set<String>> blockedItems = new LinkedHashMap<>();
    private final Map<UUID, Location[]> selections = new HashMap<>();

    public RegionManager(HypecodeAnarchiaCustomItems plugin, CustomItemManager itemManager) {
        this.plugin = plugin;
        this.itemManager = itemManager;
        this.file = new File(plugin.getDataFolder(), "regions.yml");
        this.wandKey = new NamespacedKey(plugin, "region_wand");
        load();
    }

    public ItemStack createWand() {
        ItemStack wand = createConfiguredItem("regions.wand", "BLAZE_ROD", "&e⚡ &fRóżdżka regionów", Arrays.asList(
                "&7Lewy przycisk: &fpunkt 1", "&7Prawy przycisk: &fpunkt 2"));
        ItemMeta meta = wand.getItemMeta();
        meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
        wand.setItemMeta(meta);
        return wand;
    }

    public boolean isWand(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    public void setSelection(Player player, Location location, boolean first) {
        Location[] selection = selections.computeIfAbsent(player.getUniqueId(), ignored -> new Location[2]);
        selection[first ? 0 : 1] = location;
    }

    public Region createRegion(String name, String type, Player player) {
        Location[] selection = selections.get(player.getUniqueId());
        if (selection == null || selection[0] == null || selection[1] == null || !selection[0].getWorld().equals(selection[1].getWorld())) {
            return null;
        }
        Region region = new Region(
                name,
                type.toLowerCase(Locale.ROOT),
                selection[0].getWorld().getName(),
                Math.min(selection[0].getBlockX(), selection[1].getBlockX()),
                Math.min(selection[0].getBlockY(), selection[1].getBlockY()),
                Math.min(selection[0].getBlockZ(), selection[1].getBlockZ()),
                Math.max(selection[0].getBlockX(), selection[1].getBlockX()),
                Math.max(selection[0].getBlockY(), selection[1].getBlockY()),
                Math.max(selection[0].getBlockZ(), selection[1].getBlockZ())
        );
        regions.put(normalize(name), region);
        selections.remove(player.getUniqueId());
        save();
        return region;
    }

    public boolean hasRegion(String name) {
        return regions.containsKey(normalize(name));
    }

    public List<String> getRegionNames() {
        List<String> names = new ArrayList<>();
        for (Region region : regions.values()) {
            names.add(region.getName());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public boolean deleteRegion(String name) {
        String key = normalize(name);
        if (regions.remove(key) == null) {
            return false;
        }
        blockedItems.remove(key);
        save();
        return true;
    }

    public boolean isBlocked(Location location, String itemId) {
        if (location == null || location.getWorld() == null || itemId == null) {
            return false;
        }
        for (Map.Entry<String, Region> entry : regions.entrySet()) {
            Region region = entry.getValue();
            if (region.getWorldName().equals(location.getWorld().getName())
                    && location.getBlockX() >= region.getMinX() && location.getBlockX() <= region.getMaxX()
                    && location.getBlockY() >= region.getMinY() && location.getBlockY() <= region.getMaxY()
                    && location.getBlockZ() >= region.getMinZ() && location.getBlockZ() <= region.getMaxZ())
            {
                if ("spawn".equalsIgnoreCase(region.getType()) || isItemBlocked(entry.getKey(), itemId)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean toggleBlockedItem(String regionName, String itemId) {
        String key = normalize(regionName);
        Set<String> items = blockedItems.computeIfAbsent(key, ignored -> new HashSet<>());
        boolean blocked;
        if (items.contains(itemId.toLowerCase(Locale.ROOT))) {
            items.remove(itemId.toLowerCase(Locale.ROOT));
            blocked = false;
            if (items.isEmpty()) {
                blockedItems.remove(key);
            }
        } else {
            items.add(itemId.toLowerCase(Locale.ROOT));
            blocked = true;
        }
        save();
        return blocked;
    }

    public boolean isItemBlocked(String regionName, String itemId) {
        for (String blockedItemId : blockedItems.getOrDefault(normalize(regionName), Collections.emptySet())) {
            if (blockedItemId.equalsIgnoreCase(itemId)) {
                return true;
            }
        }
        return false;
    }

    public void cycleRegionType(String regionName) {
        String key = normalize(regionName);
        Region region = regions.get(key);
        if (region == null) return;
        String nextType = switch (region.getType()) {
            case "spawn" -> "pvp";
            case "pvp" -> "custom";
            default -> "spawn";
        };
        regions.put(key, new Region(region.getName(), nextType, region.getWorldName(), region.getMinX(), region.getMinY(), region.getMinZ(),
                region.getMaxX(), region.getMaxY(), region.getMaxZ()));
        save();
    }

    public void openMenu(Player player, int page) {
        List<Region> entries = new ArrayList<>(regions.values());
        entries.sort(Comparator.comparing(Region::getName, String.CASE_INSENSITIVE_ORDER));
        List<Integer> itemSlots = getItemSlots("regions.list-menu.item-slots");
        int maxPage = Math.max(0, (entries.size() - 1) / itemSlots.size());
        int safePage = Math.max(0, Math.min(page, maxPage));
        Inventory inventory = Bukkit.createInventory(new RegionMenuHolder(safePage), getMenuSize("regions.list-menu.size"),
                configuredText("regions.list-menu.title", "&e⚡ &fREGIONY &7({page}/{pages})", "page", String.valueOf(safePage + 1), "pages", String.valueOf(maxPage + 1)));
        ItemStack filler = createConfiguredItem("regions.list-menu.filler", "GRAY_STAINED_GLASS_PANE", " ", Collections.emptyList());
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler);
        }

        int start = safePage * itemSlots.size();
        for (int index = 0; index < itemSlots.size() && start + index < entries.size(); index++) {
            Region region = entries.get(start + index);
            inventory.setItem(itemSlots.get(index), createConfiguredItem("regions.list-menu.region-item", "PAPER", "&e{name}", Arrays.asList(
                    "&8» &7Typ: &f{type}", "", "&aKliknij LPM, aby zarządzać blokadami!", "&cKliknij PPM, aby usunąć!"),
                    "name", region.getName(), "type", region.getType().toUpperCase(Locale.ROOT)));
        }
        if (safePage > 0) {
            setConfiguredItem(inventory, "regions.list-menu.previous-button", "ARROW", "&e← Poprzednia strona", Collections.emptyList());
        }
        setConfiguredItem(inventory, "regions.list-menu.close-button", "BARRIER", "&cZamknij", Collections.emptyList());
        setConfiguredItem(inventory, "regions.list-menu.instructions-button", "BOOK", "&6Jak dodać region?", Arrays.asList("&7Kliknij, aby otworzyć instrukcję.", "&7Użyj komendy &f/hypcodeitems region wand"));
        if (safePage < maxPage) {
            setConfiguredItem(inventory, "regions.list-menu.next-button", "ARROW", "&eNastępna strona →", Collections.emptyList());
        }
        player.openInventory(inventory);
    }

    public boolean isMenu(Inventory inventory) {
        return inventory != null && inventory.getHolder() instanceof RegionMenuHolder;
    }

    public int getMenuPage(Inventory inventory) {
        return ((RegionMenuHolder) inventory.getHolder()).getPage();
    }

    public String getRegionNameAt(Inventory inventory, int slot) {
        List<Integer> itemSlots = getItemSlots("regions.list-menu.item-slots");
        int itemIndex = itemSlots.indexOf(slot);
        if (itemIndex < 0 || !isMenu(inventory)) {
            return null;
        }
        List<Region> entries = new ArrayList<>(regions.values());
        entries.sort(Comparator.comparing(Region::getName, String.CASE_INSENSITIVE_ORDER));
        int index = getMenuPage(inventory) * itemSlots.size() + itemIndex;
        return index < entries.size() ? entries.get(index).getName() : null;
    }

    public void openRegionBlocksMenu(Player player, String regionName, int page) {
        Region region = regions.get(normalize(regionName));
        if (region == null) {
            plugin.getMessages().send(player, "region.not-exists", "name", regionName);
            openMenu(player, 0);
            return;
        }
        List<String> itemIds = new ArrayList<>(blockedItems.getOrDefault(normalize(regionName), Collections.emptySet()));
        itemIds.sort(String.CASE_INSENSITIVE_ORDER);
        List<Integer> itemSlots = getItemSlots("regions.blocks-menu.item-slots");
        int maxPage = Math.max(0, (itemIds.size() - 1) / itemSlots.size());
        int safePage = Math.max(0, Math.min(page, maxPage));
        Inventory inventory = Bukkit.createInventory(new RegionBlocksMenuHolder(region.getName(), safePage), getMenuSize("regions.blocks-menu.size"),
                configuredText("regions.blocks-menu.title", "&e⚡ &fBLOKADY: {region} &7({page}/{pages})", "region", region.getName().toUpperCase(Locale.ROOT), "page", String.valueOf(safePage + 1), "pages", String.valueOf(maxPage + 1)));
        ItemStack filler = createConfiguredItem("regions.blocks-menu.filler", "GRAY_STAINED_GLASS_PANE", " ", Collections.emptyList());
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler);
        }
        int start = safePage * itemSlots.size();
        for (int index = 0; index < itemSlots.size() && start + index < itemIds.size(); index++) {
            ItemStack item = itemManager.create(itemIds.get(start + index));
            if (item != null) {
                inventory.setItem(itemSlots.get(index), item);
            }
        }
        if (safePage > 0) {
            setConfiguredItem(inventory, "regions.blocks-menu.previous-button", "ARROW", "&e← Poprzednia strona", Collections.emptyList());
        }
        String spawnColor = "spawn".equalsIgnoreCase(region.getType()) ? "§e" : "§7";
        String pvpColor = "pvp".equalsIgnoreCase(region.getType()) ? "§e" : "§7";
        String customColor = "custom".equalsIgnoreCase(region.getType()) ? "§e" : "§7";
        setConfiguredItem(inventory, "regions.blocks-menu.type-button", "REPEATER", "&6Typ regionu", Arrays.asList("&8» &7Wybierz typ regionu:", "&8➤ {spawn}Spawn &7- blokuje wszystkie przedmioty", "&8➤ {pvp}PvP &7- blokuje niszczenie", "&8➤ {custom}Custom &7- własna lista blokad", "", "&aKliknij LPM, aby przełączyć!", "", "&7Aktualny typ: &f{type}"), "spawn", spawnColor, "pvp", pvpColor, "custom", customColor, "type", region.getType().toUpperCase(Locale.ROOT));
        setConfiguredItem(inventory, "regions.blocks-menu.back-button", "BARRIER", "&cPowrót do regionów", Collections.emptyList());
        setConfiguredItem(inventory, "regions.blocks-menu.add-button", "LIME_DYE", "&eDodaj blokadę", Arrays.asList("", "&8» &7Dodaj przedmiot do listy blokad", "&8» &7w tym regionie.", "", "&aKliknij LPM, aby dodać!"));
        if (safePage < maxPage) {
            setConfiguredItem(inventory, "regions.blocks-menu.next-button", "ARROW", "&eNastępna strona →", Collections.emptyList());
        }
        player.openInventory(inventory);
    }

    public boolean isRegionBlocksMenu(Inventory inventory) {
        return inventory != null && inventory.getHolder() instanceof RegionBlocksMenuHolder;
    }

    public String getRegionBlocksMenuRegion(Inventory inventory) {
        return ((RegionBlocksMenuHolder) inventory.getHolder()).getRegionName();
    }

    public int getRegionBlocksMenuPage(Inventory inventory) {
        return ((RegionBlocksMenuHolder) inventory.getHolder()).getPage();
    }

    public void openBlockedItemsMenu(Player player, String regionName, int page) {
        Region region = regions.get(normalize(regionName));
        if (region == null) {
            plugin.getMessages().send(player, "region.not-exists", "name", regionName);
            openMenu(player, 0);
            return;
        }
        List<String> itemIds = new ArrayList<>();
        for (String itemId : itemManager.getItemIds()) {
            if (!isItemBlocked(region.getName(), itemId)) {
                itemIds.add(itemId);
            }
        }
        List<Integer> itemSlots = getItemSlots("regions.items-menu.item-slots");
        int maxPage = Math.max(0, (itemIds.size() - 1) / itemSlots.size());
        int safePage = Math.max(0, Math.min(page, maxPage));
        Inventory inventory = Bukkit.createInventory(new RegionItemsMenuHolder(region.getName(), safePage), getMenuSize("regions.items-menu.size"),
                configuredText("regions.items-menu.title", "&e⚡ &fDODAJ BLOKADĘ: {region} &7({page}/{pages})", "region", region.getName().toUpperCase(Locale.ROOT), "page", String.valueOf(safePage + 1), "pages", String.valueOf(maxPage + 1)));
        ItemStack filler = createConfiguredItem("regions.items-menu.filler", "GRAY_STAINED_GLASS_PANE", " ", Collections.emptyList());
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler);
        }
        int start = safePage * itemSlots.size();
        for (int index = 0; index < itemSlots.size() && start + index < itemIds.size(); index++) {
            String itemId = itemIds.get(start + index);
            ItemStack item = itemManager.create(itemId);
            if (item != null) {
                ItemMeta meta = item.getItemMeta();
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add("");
                lore.addAll(configuredLore("regions.items-menu.item-lore", Arrays.asList("&a✔ Przedmiot może zostać zablokowany", "&eKliknij, aby dodać blokadę!")));
                meta.setLore(lore);
                item.setItemMeta(meta);
                inventory.setItem(itemSlots.get(index), item);
            }
        }
        if (safePage > 0) {
            setConfiguredItem(inventory, "regions.items-menu.previous-button", "ARROW", "&e← Poprzednia strona", Collections.emptyList());
        }
        setConfiguredItem(inventory, "regions.items-menu.back-button", "BARRIER", "&cPowrót do blokad", Collections.emptyList());
        if (safePage < maxPage) {
            setConfiguredItem(inventory, "regions.items-menu.next-button", "ARROW", "&eNastępna strona →", Collections.emptyList());
        }
        player.openInventory(inventory);
    }

    public boolean isBlockedItemsMenu(Inventory inventory) {
        return inventory != null && inventory.getHolder() instanceof RegionItemsMenuHolder;
    }

    public String getBlockedItemsMenuRegion(Inventory inventory) {
        return ((RegionItemsMenuHolder) inventory.getHolder()).getRegionName();
    }

    public int getBlockedItemsMenuPage(Inventory inventory) {
        return ((RegionItemsMenuHolder) inventory.getHolder()).getPage();
    }

    public void openInstructions(Player player) {
        ItemStack book = new ItemStack(itemManager.material(plugin.getConfig().getString("regions.instruction-book.material", "WRITTEN_BOOK"), "BOOK"));
        BookMeta meta = (BookMeta) book.getItemMeta();
        meta.setTitle(configuredText("regions.instruction-book.title", "Jak dodać region?"));
        meta.setAuthor(configuredText("regions.instruction-book.author", "Hypecode"));
        meta.setPages(configuredLore("regions.instruction-book.pages", Collections.singletonList("&6&lJak dodać region?\n\n&7» &eRegiony tworzysz komendami:\n&8- &f/hypcodeitems region wand\n\n&7» &eZaznacz 2 punkty różdżką:\n&8- &f/hypcodeitems region create <nazwa> <spawn|pvp|custom>\n&8- &f/hypcodeitems region list\n&8- &f/hypcodeitems region delete <nazwa>")));
        book.setItemMeta(meta);
        player.openBook(book);
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration configuration = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = configuration.getConfigurationSection("regions");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            ConfigurationSection regionSection = section.getConfigurationSection(key);
            if (regionSection == null) continue;
            regions.put(normalize(key), new Region(
                    regionSection.getString("name", key),
                    regionSection.getString("type", "custom"),
                    regionSection.getString("world"),
                    regionSection.getInt("min.x"), regionSection.getInt("min.y"), regionSection.getInt("min.z"),
                    regionSection.getInt("max.x"), regionSection.getInt("max.y"), regionSection.getInt("max.z")
            ));
            blockedItems.put(normalize(key), new HashSet<>(regionSection.getStringList("blocked-items")));
        }
    }

    private void save() {
        YamlConfiguration configuration = new YamlConfiguration();
        for (Region region : regions.values()) {
            String path = "regions." + normalize(region.getName());
            configuration.set(path + ".name", region.getName());
            configuration.set(path + ".type", region.getType());
            configuration.set(path + ".world", region.getWorldName());
            configuration.set(path + ".min.x", region.getMinX());
            configuration.set(path + ".min.y", region.getMinY());
            configuration.set(path + ".min.z", region.getMinZ());
            configuration.set(path + ".max.x", region.getMaxX());
            configuration.set(path + ".max.y", region.getMaxY());
            configuration.set(path + ".max.z", region.getMaxZ());
            configuration.set(path + ".blocked-items", new ArrayList<>(blockedItems.getOrDefault(normalize(region.getName()), Collections.emptySet())));
        }
        try {
            configuration.save(file);
        } catch (IOException exception) {
            plugin.getLogger().warning("Nie udało się zapisać regions.yml: " + exception.getMessage());
        }
    }

    private String normalize(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    public int getSlot(String path, int fallback) {
        return plugin.getConfig().getInt(path + ".slot", fallback);
    }

    public boolean isListItemSlot(int slot) { return getItemSlots("regions.list-menu.item-slots").contains(slot); }
    public boolean isBlocksItemSlot(int slot) { return getItemSlots("regions.blocks-menu.item-slots").contains(slot); }
    public boolean isItemsItemSlot(int slot) { return getItemSlots("regions.items-menu.item-slots").contains(slot); }

    private int getMenuSize(String path) {
        int size = plugin.getConfig().getInt(path, 54);
        return size >= 9 && size <= 54 && size % 9 == 0 ? size : 54;
    }

    private List<Integer> getItemSlots(String path) {
        List<Integer> slots = new ArrayList<>();
        String configured = plugin.getConfig().getString(path, "0-44");
        for (String part : configured.split(",")) {
            String[] range = part.trim().split("-", 2);
            try {
                int from = Integer.parseInt(range[0].trim());
                int to = range.length == 2 ? Integer.parseInt(range[1].trim()) : from;
                for (int slot = Math.min(from, to); slot <= Math.max(from, to); slot++) if (slot >= 0 && slot < 54 && !slots.contains(slot)) slots.add(slot);
            } catch (NumberFormatException ignored) { }
        }
        if (slots.isEmpty()) for (int slot = 0; slot < REGIONS_PER_PAGE; slot++) slots.add(slot);
        return slots;
    }

    private void setConfiguredItem(Inventory inventory, String path, String material, String name, List<String> lore, String... placeholders) {
        int slot = getSlot(path, -1);
        if (plugin.getConfig().getBoolean(path + ".enabled", true) && slot >= 0 && slot < inventory.getSize()) inventory.setItem(slot, createConfiguredItem(path, material, name, lore, placeholders));
    }

    private ItemStack createConfiguredItem(String path, String material, String name, List<String> lore, String... placeholders) {
        return itemManager.createPlain(plugin.getConfig().getString(path + ".material", material), configuredText(path + ".name", name, placeholders), configuredLore(path + ".lore", lore, placeholders));
    }

    private List<String> configuredLore(String path, List<String> fallback, String... placeholders) {
        List<String> lines = plugin.getConfig().getStringList(path);
        if (lines.isEmpty()) lines = fallback;
        List<String> result = new ArrayList<>();
        for (String line : lines) result.add(formatConfiguredText(line, placeholders));
        return result;
    }

    private String configuredText(String path, String fallback, String... placeholders) {
        String text = plugin.getConfig().getString(path, fallback);
        return formatConfiguredText(text, placeholders);
    }

    private String formatConfiguredText(String text, String... placeholders) {
        for (int i = 0; i < placeholders.length; i += 2) {
            if (i + 1 < placeholders.length) {
                text = text.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
            }
        }
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', text);
    }
}
