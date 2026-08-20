package io.hypecode.logowanie;

import io.hypecode.logowanie.commands.LoginCommand;
import io.hypecode.logowanie.commands.RegisterCommand;
import io.hypecode.logowanie.listeners.PlayerListener;
import io.hypecode.logowanie.manager.DatabaseManager;
import io.hypecode.logowanie.manager.LoginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

public final class HypecodeLogowanie extends JavaPlugin {

    private DatabaseManager databaseManager;
    private LoginManager loginManager;

    @Override
    public void onEnable() {
        // Zapisz domyślny plik konfiguracyjny, jeśli nie istnieje.
        saveDefaultConfig();

        // Inicjalizacja menedżera bazy danych (w tym przypadku prosty YAML).
        this.databaseManager = new DatabaseManager(this, getConfig().getString("database.type", "YAML"));
        this.databaseManager.connect();

        // Inicjalizacja menedżera logowania.
        this.loginManager = new LoginManager(this, databaseManager);

        // Rejestracja słuchaczy eventów.
        getServer().getPluginManager().registerEvents(new PlayerListener(this, loginManager), this);

        // Rejestracja komend.
        Objects.requireNonNull(getCommand("register")).setExecutor(new RegisterCommand(this, loginManager));
        Objects.requireNonNull(getCommand("login")).setExecutor(new LoginCommand(this, loginManager));

        getLogger().info("HYPECODE-LOGOWANIE zostal uruchomiony poprawnie.");
    }

    @Override
    public void onDisable() {
        // Zamknij połączenie z bazą danych, jeśli jest aktywne.
        if (databaseManager != null) {
            databaseManager.disconnect();
        }
        getLogger().info("HYPECODE-LOGOWANIE zostal wylaczony.");
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public LoginManager getLoginManager() {
        return loginManager;
    }
}