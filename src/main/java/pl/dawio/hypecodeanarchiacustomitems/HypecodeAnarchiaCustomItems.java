package pl.dawio.hypecodeanarchiacustomitems;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public final class HypecodeAnarchiaCustomItems extends JavaPlugin {

    private MessageManager messages;
    private CustomItemManager itemManager;
    private RegionManager regionManager;
    private CustomItemsListener itemsListener;

    private static final String[] ITEM_CONFIGS = {
            "items/sniezka.yml",
            "items/krewwampira.yml",
            "items/magicznycukierek.yml",
            "items/wedkasurferka.yml",
            "items/zatrutyolowek.yml",
            "items/kostkarubika.yml",
            "items/nieskonczonafajerwerka.yml",
            "items/anarchicznytrojzab.yml",
            "items/marchewkowakusza.yml",
            "items/lukkupidyna.yml",
            "items/piekielnatarcza.yml",
            "items/piernik.yml",
            "items/smoczymiecz.yml",
            "items/zlamaneserce.yml",
            "items/sakiewkadropu.yml",
            "items/koronaanarchii.yml"
    };

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);

        for (String itemConfig : ITEM_CONFIGS) {
            File file = new File(getDataFolder(), itemConfig);
            if (!file.exists()) {
                saveResource(itemConfig, false);
            }
        }

        this.messages = new MessageManager(this);
        this.itemManager = new CustomItemManager(this);
        this.regionManager = new RegionManager(this, itemManager);

        this.itemsListener = new CustomItemsListener(this, itemManager, regionManager);

        AnarchiaCustomItemsCommand command = new AnarchiaCustomItemsCommand(this, itemManager, regionManager);
        if (getCommand("hypcodeitems") != null) {
            getCommand("hypcodeitems").setExecutor(command);
            getCommand("hypcodeitems").setTabCompleter(command);
        }

        Bukkit.getPluginManager().registerEvents(itemsListener, this);
        Bukkit.getPluginManager().registerEvents(new RegionListener(this, regionManager), this);

        itemsListener.startTasks();
        getLogger().info("HypecodeAnarchiaCustomItems zaladowano pomyslnie (Minecraft 1.21.4)!");
    }

    @Override
    public void onDisable() {
        if (itemsListener != null) {
            itemsListener.stopTasks();
        }
    }

    public MessageManager getMessages() {
        return messages;
    }

    public CustomItemManager getItemManager() {
        return itemManager;
    }

    public RegionManager getRegionManager() {
        return regionManager;
    }
}
