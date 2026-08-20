package pl.hypecode.logowanie;

import org.bukkit.GameMode;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.Messenger;
import pl.hypecode.logowanie.command.LoginCommand;
import pl.hypecode.logowanie.command.RegisterCommand;
import pl.hypecode.logowanie.listener.PlayerEventsListener;
import pl.hypecode.logowanie.manager.DatabaseManager;
import pl.hypecode.logowanie.manager.LoginManager;
import pl.hypecode.logowanie.util.ChatUtil;

import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class HypecodeLogowanie extends JavaPlugin {

    private DatabaseManager databaseManager;
    private LoginManager loginManager;
    private ChatUtil chatUtil;

    @Override
    public void onEnable() {
        // Zapisanie domyślnej konfiguracji, jeśli nie istnieje
        saveDefaultConfig();
        
        // Inicjalizacja narzędzia do wiadomości
        this.chatUtil = new ChatUtil(this);

        // Inicjalizacja menedżerów
        this.databaseManager = new DatabaseManager(this);
        this.loginManager = new LoginManager(this, databaseManager, chatUtil);

        // Rejestracja zdarzeń
        getServer().getPluginManager().registerEvents(new PlayerEventsListener(this, loginManager, chatUtil), this);

        // Rejestracja komend
        Objects.requireNonNull(getCommand("login")).setExecutor(new LoginCommand(loginManager, chatUtil));
        Objects.requireNonNull(getCommand("register")).setExecutor(new RegisterCommand(loginManager, chatUtil));

        // Rejestracja kanału BungeeCord/Velocity do komunikacji
        // To pozwoli nam odbierać i wysyłać dane przez proxy
        if (getServer().getMessenger() != null) {
            Messenger messenger = getServer().getMessenger();
            messenger.registerOutgoingPluginChannel(this, "BungeeCord");
            messenger.registerIncomingPluginChannel(this, "BungeeCord", loginManager);
            // Velocity uses a different channel for player info, register it as well
            messenger.registerIncomingPluginChannel(this, "velocity:playerinfo", loginManager);
            getLogger().info("Zarejestrowano kanały BungeeCord i Velocity dla komunikacji z proxy.");
        } else {
            getLogger().warning("Nie można zarejestrować kanałów BungeeCord/Velocity, Messenger jest null.");
        }

        getLogger().info("HYPECODE-LOGOWANIE został włączony!");
    }

    @Override
    public void onDisable() {
        // Zapisanie danych do bazy danych przed wyłączeniem
        if (databaseManager != null) {
            databaseManager.saveData();
        }
        
        // Wyrejestrowanie kanału BungeeCord
        if (getServer().getMessenger() != null) {
            Messenger messenger = getServer().getMessenger();
            messenger.unregisterOutgoingPluginChannel(this, "BungeeCord");
            messenger.unregisterIncomingPluginChannel(this, "BungeeCord", loginManager);
            messenger.unregisterIncomingPluginChannel(this, "velocity:playerinfo", loginManager);
        }
        
        getLogger().info("HYPECODE-LOGOWANIE został wyłączony!");
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public LoginManager getLoginManager() {
        return loginManager;
    }
    
    public ChatUtil getChatUtil() {
        return chatUtil;
    }

    // Metody pomocnicze do odczytywania konfiguracji
    public String getMessage(String path) {
        return getConfig().getString("messages." + path, "Błąd konfiguracji: 'messages." + path + "'");
    }

    public int getSettingInt(String path) {
        return getConfig().getInt("settings." + path);
    }

    public boolean getSettingBoolean(String path) {
        return getConfig().getBoolean("settings." + path);
    }
    
    public String getSettingString(String path) {
        return getConfig().getString("settings." + path);
    }

    public String getDatabaseType() {
        return getConfig().getString("database.type", "YAML");
    }

    public String getMysqlHost() {
        return getConfig().getString("database.mysql.host", "localhost");
    }

    public int getMysqlPort() {
        return getConfig().getInt("database.mysql.port", 3306);
    }

    public String getMysqlDatabase() {
        return getConfig().getString("database.mysql.database", "minecraft");
    }

    public String getMysqlUsername() {
        return getConfig().getString("database.mysql.username", "root");
    }

    public String getMysqlPassword() {
        return getConfig().getString("database.mysql.password", "password");
    }
    
    public boolean getMysqlUseSSL() {
        return getConfig().getBoolean("database.mysql.useSSL", false);
    }

    public boolean getMysqlVerifyServerCertificate() {
        return getConfig().getBoolean("database.mysql.verifyServerCertificate", false);
    }

    public GameMode getDefaultGameModeAfterLogin() {
        String modeName = getConfig().getString("settings.default_gamemode_after_login", "SURVIVAL");
        try {
            return GameMode.valueOf(modeName.toUpperCase());
        } catch (IllegalArgumentException e) {
            getLogger().log(Level.WARNING, "Nieprawidłowy tryb gry w config.yml: " + modeName + ". Używam SURVIVAL.");
            return GameMode.SURVIVAL;
        }
    }
}
