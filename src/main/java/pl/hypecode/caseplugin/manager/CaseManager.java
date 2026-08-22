package pl.hypecode.caseplugin.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import pl.hypecode.caseplugin.HypeCasePlugin;
import pl.hypecode.caseplugin.model.CaseModel;
import pl.hypecode.caseplugin.model.CaseReward;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class CaseManager {
    private final HypeCasePlugin plugin;
    private final Map<String, CaseModel> cases = new LinkedHashMap<>();
    private File dataFile;
    private FileConfiguration dataConfig;

    public CaseManager(HypeCasePlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "cases.yml");
        load();
    }

    public void load() {
        cases.clear();
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        if (!dataFile.exists()) {
            if (plugin.getResource("cases.yml") != null) {
                plugin.saveResource("cases.yml", false);
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);

        ConfigurationSection casesSection = dataConfig.getConfigurationSection("cases");
        if (casesSection != null) {
            for (String key : casesSection.getKeys(false)) {
                String name = casesSection.getString(key + ".name", key);
                CaseModel crate = new CaseModel(key, name);

                List<?> rewardList = casesSection.getList(key + ".rewards");
                if (rewardList != null) {
                    for (Object obj : rewardList) {
                        if (obj instanceof Map) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> map = (Map<String, Object>) obj;
                            ItemStack item = (ItemStack) map.get("item");
                            double chance = 10.0;
                            if (map.get("chance") instanceof Number) {
                                chance = ((Number) map.get("chance")).doubleValue();
                            }
                            if (item != null) {
                                crate.getRewards().add(new CaseReward(item, chance));
                            }
                        }
                    }
                }

                List<String> locStrings = casesSection.getStringList(key + ".locations");
                for (String s : locStrings) {
                    Location loc = parseLocation(s);
                    if (loc != null) {
                        crate.addLocation(loc);
                    }
                }
                cases.put(key.toLowerCase(), crate);
            }
        }

        if (cases.isEmpty()) {
            createDefaultCase();
        }
    }

    private void createDefaultCase() {
        CaseModel def = new CaseModel("ana", "&4&lSkrzynia Anarchiczna");
        def.getRewards().add(new CaseReward(new ItemStack(Material.ENDER_PEARL, 8), 25.0));
        def.getRewards().add(new CaseReward(new ItemStack(Material.GOLDEN_APPLE, 16), 20.0));
        def.getRewards().add(new CaseReward(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 2), 5.0));
        def.getRewards().add(new CaseReward(new ItemStack(Material.NETHERITE_CHESTPLATE, 1), 2.5));
        def.getRewards().add(new CaseReward(new ItemStack(Material.NETHERITE_SWORD, 1), 3.0));
        def.getRewards().add(new CaseReward(new ItemStack(Material.DIAMOND, 32), 15.0));
        cases.put("ana", def);
        save();
    }

    public void save() {
        if (dataConfig == null) {
            dataConfig = new YamlConfiguration();
        }
        dataConfig.set("cases", null);
        for (CaseModel crate : cases.values()) {
            String path = "cases." + crate.getId();
            dataConfig.set(path + ".name", crate.getDisplayName());

            List<Map<String, Object>> rewardList = new ArrayList<>();
            for (CaseReward r : crate.getRewards()) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("item", r.getItem());
                map.put("chance", r.getChance());
                rewardList.add(map);
            }
            dataConfig.set(path + ".rewards", rewardList);

            List<String> locStrings = new ArrayList<>();
            for (Location loc : crate.getLocations()) {
                locStrings.add(serializeLocation(loc));
            }
            dataConfig.set(path + ".locations", locStrings);
        }
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            dataConfig.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Nie mozna zapisac cases.yml: " + e.getMessage());
        }
    }

    public CaseModel getCase(String id) {
        if (id == null) return null;
        return cases.get(id.toLowerCase());
    }

    public Collection<CaseModel> getAllCases() {
        return cases.values();
    }

    public boolean createCase(String id) {
        if (cases.containsKey(id.toLowerCase())) return false;
        CaseModel model = new CaseModel(id.toLowerCase(), id);
        cases.put(id.toLowerCase(), model);
        save();
        return true;
    }

    public CaseModel getCaseByLocation(Location loc) {
        if (loc == null) return null;
        for (CaseModel model : cases.values()) {
            if (model.hasLocation(loc)) {
                return model;
            }
        }
        return null;
    }

    private String serializeLocation(Location loc) {
        return (loc.getWorld() != null ? loc.getWorld().getName() : "world") + ";" + loc.getBlockX() + ";" + loc.getBlockY() + ";" + loc.getBlockZ();
    }

    private Location parseLocation(String s) {
        try {
            String[] parts = s.split(";");
            if (parts.length >= 4) {
                World w = Bukkit.getWorld(parts[0]);
                if (w != null) {
                    int x = Integer.parseInt(parts[1]);
                    int y = Integer.parseInt(parts[2]);
                    int z = Integer.parseInt(parts[3]);
                    return new Location(w, x, y, z);
                }
            }
        } catch (Exception ignored) {}
        return null;
    }
}
