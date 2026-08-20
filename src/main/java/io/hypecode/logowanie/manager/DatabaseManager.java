package io.hypecode.logowanie.manager;

import io.hypecode.logowanie.HypecodeLogowanie;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Menedżer bazy danych do przechowywania danych logowania graczy.
 * Obecnie implementuje prosty system YAML.
 */
public class DatabaseManager {

    private final HypecodeLogowanie plugin;
    private String databaseType; // Zmieniono na niemodyfikowalne, aby umożliwić zmianę w connect()
    private File playersFile;
    private YamlConfiguration playersConfig;

    // Cache dla danych graczy, aby uniknąć ciągłego odczytu z pliku.
    private final Map<String, PlayerData> playerDataCache = new HashMap<>();

    public DatabaseManager(HypecodeLogowanie plugin, String databaseType) {
        this.plugin = plugin;
        this.databaseType = databaseType; // Inicjalizacja
    }

    public void connect() {
        // W przyszłości można dodać obsługę MySQL, a na razie tylko YAML.
        if (databaseType.equalsIgnoreCase("YAML")) {
            playersFile = new File(plugin.getDataFolder(), "players.yml");
            if (!playersFile.exists()) {
                try {
                    playersFile.createNewFile();
                } catch (IOException e) {
                    plugin.getLogger().severe("Nie mozna utworzyc pliku players.yml: " + e.getMessage());
                }
            }
            playersConfig = YamlConfiguration.loadConfiguration(playersFile);
            loadCacheFromYaml();
            plugin.getLogger().info("Połączono z bazą danych YAML.");
        } else {
            plugin.getLogger().warning("Nieznany typ bazy danych: " + databaseType + ". Uzywam domyslnego YAML.");
            // W przypadku nieznanego typu, wracamy do YAML
            this.databaseType = "YAML"; // Upewnij się, że wewnętrznie również używamy YAML
            connect(); // Ponowna próba połączenia z YAML
        }
    }

    public void disconnect() {
        saveCacheToYaml(); // Zapisz cache przed rozłączeniem.
        plugin.getLogger().info("Rozlaczono z baza danych.");
    }

    // Wczytaj dane z pliku YAML do pamięci
    private void loadCacheFromYaml() {
        playerDataCache.clear();
        if (playersConfig.getConfigurationSection("players") != null) {
            for (String playerName : playersConfig.getConfigurationSection("players").getKeys(false)) {
                String path = "players." + playerName + ".";
                String passwordHash = playersConfig.getString(path + "passwordHash");
                // Sprawdź, czy UUID jest prawidłowo zapisane, aby uniknąć błędu parsowania
                String uuidString = playersConfig.getString(path + "uuid");
                UUID uuid = null;
                try {
                    if (uuidString != null) {
                        uuid = UUID.fromString(uuidString);
                    }
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Nieprawidlowy format UUID dla gracza " + playerName + ": " + uuidString + ". Pomijam UUID.");
                }
                boolean isPremium = playersConfig.getBoolean(path + "isPremium", false);
                playerDataCache.put(playerName.toLowerCase(), new PlayerData(playerName, uuid, passwordHash, isPremium));
            }
        }
    }

    // Zapisz dane z pamięci do pliku YAML
    private void saveCacheToYaml() {
        for (PlayerData data : playerDataCache.values()) {
            String path = "players." + data.getPlayerName() + ".";
            playersConfig.set(path + "passwordHash", data.getPasswordHash());
            // Zapisz UUID tylko jeśli nie jest null
            if (data.getUuid() != null) {
                playersConfig.set(path + "uuid", data.getUuid().toString());
            } else {
                playersConfig.set(path + "uuid", null);
            }
            playersConfig.set(path + "isPremium", data.isPremium());
        }
        try {
            playersConfig.save(playersFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Nie mozna zapisac pliku players.yml: " + e.getMessage());
        }
    }

    public boolean isRegistered(String playerName) {
        return playerDataCache.containsKey(playerName.toLowerCase());
    }

    public boolean isPremium(String playerName) {
        PlayerData data = playerDataCache.get(playerName.toLowerCase());
        return data != null && data.isPremium();
    }

    public String getPasswordHash(String playerName) {
        PlayerData data = playerDataCache.get(playerName.toLowerCase());
        return data != null ? data.getPasswordHash() : null;
    }

    public void registerPlayer(String playerName, UUID uuid, String passwordHash, boolean isPremium) {
        // Upewnij się, że uuid nie jest nullem, jeśli jest to gracz premium.
        // UUID graczy cracked nie jest istotne w kontekście unikalności.
        PlayerData newData = new PlayerData(playerName, uuid, passwordHash, isPremium);
        playerDataCache.put(playerName.toLowerCase(), newData);
        saveCacheToYaml(); // Zapisz od razu po zmianie
        plugin.getLogger().info("Zarejestrowano gracza: " + playerName + " (UUID: " + uuid + ", Premium: " + isPremium + ").");
    }

    public void deletePlayer(String playerName) {
        playerDataCache.remove(playerName.toLowerCase());
        playersConfig.set("players." + playerName, null); // Usun z configu YAML
        saveCacheToYaml(); // Zapisz od razu po zmianie
        plugin.getLogger().info("Usunieto dane gracza: " + playerName + ".");
    }

    // Wewnętrzna klasa do przechowywania danych gracza
    private static class PlayerData {
        private final String playerName;
        private final UUID uuid;
        private final String passwordHash;
        private final boolean isPremium;

        public PlayerData(String playerName, UUID uuid, String passwordHash, boolean isPremium) {
            this.playerName = playerName;
            this.uuid = uuid;
            this.passwordHash = passwordHash;
            this.isPremium = isPremium;
        }

        public String getPlayerName() {
            return playerName;
        }

        public UUID getUuid() {
            return uuid;
        }

        public String getPasswordHash() {
            return passwordHash;
        }

        public boolean isPremium() {
            return isPremium;
        }
    }
}