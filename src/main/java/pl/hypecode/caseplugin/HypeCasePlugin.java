package pl.hypecode.caseplugin;

import org.bukkit.plugin.java.JavaPlugin;
import pl.hypecode.caseplugin.command.CaseCommand;
import pl.hypecode.caseplugin.listener.CaseBlockListener;
import pl.hypecode.caseplugin.listener.InventoryListener;
import pl.hypecode.caseplugin.manager.CaseManager;
import pl.hypecode.caseplugin.manager.KeyManager;

import java.util.Objects;

public class HypeCasePlugin extends JavaPlugin {
    private static HypeCasePlugin instance;
    private CaseManager caseManager;
    private KeyManager keyManager;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.keyManager = new KeyManager(this);
        this.caseManager = new CaseManager(this);

        CaseCommand caseCommand = new CaseCommand(this);
        Objects.requireNonNull(getCommand("hypecode-case")).setExecutor(caseCommand);
        Objects.requireNonNull(getCommand("hypecode-case")).setTabCompleter(caseCommand);

        getServer().getPluginManager().registerEvents(new CaseBlockListener(this), this);
        getServer().getPluginManager().registerEvents(new InventoryListener(this), this);

        getLogger().info("hypecode-case zostal pomyslnie wlaczony!");
    }

    @Override
    public void onDisable() {
        if (caseManager != null) {
            caseManager.save();
        }
        getLogger().info("hypecode-case zostal wylaczony.");
    }

    public static HypeCasePlugin getInstance() {
        return instance;
    }

    public CaseManager getCaseManager() {
        return caseManager;
    }

    public KeyManager getKeyManager() {
        return keyManager;
    }
}
