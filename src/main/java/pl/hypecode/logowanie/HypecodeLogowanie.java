package pl.hypecode.logowanie;

import org.bukkit.plugin.java.JavaPlugin;
import pl.hypecode.logowanie.command.LoginCommand;
import pl.hypecode.logowanie.command.RegisterCommand;
import pl.hypecode.logowanie.listener.PlayerEventsListener;
import pl.hypecode.logowanie.manager.DatabaseManager;
import pl.hypecode.logowanie.manager.LoginManager;

import java.util.Objects;

public final class HypecodeLogowanie extends JavaPlugin {

    private DatabaseManager databaseManager;
    private LoginManager loginManager;

    @Override
    public void onEnable() {
        // Zapisanie domyślnej konfiguracji, jeśli nie istnieje
        saveDefaultConfig();

        // Inicjalizacja menedżerów
        this.databaseManager = new DatabaseManager(this);
        this.loginManager = new LoginManager(this, databaseManager);

        // Rejestracja zdarzeń
        getServer().getPluginManager().registerEvents(new PlayerEventsListener(this, loginManager), this);

        // Rejestracja komend
        Objects.requireNonNull(getCommand("login")).setExecutor(new LoginCommand(loginManager));
        Objects.requireNonNull(getCommand("register")).setExecutor(new RegisterCommand(loginManager));

        getLogger().info("HYPECODE-LOGOWANIE zostal włączony!");
    }

    @Override
    public void onDisable() {
        // Zapisanie danych do bazy danych przed wyłączeniem
        if (databaseManager != null) {
            databaseManager.saveData();
        }
        getLogger().info("HYPECODE-LOGOWANIE zostal wyłączony!");
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public LoginManager getLoginManager() {
        return loginManager;
    }
}
