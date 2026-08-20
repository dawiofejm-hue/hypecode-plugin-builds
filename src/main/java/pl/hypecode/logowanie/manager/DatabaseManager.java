package pl.hypecode.logowanie.manager;

import org.bukkit.configuration.file.YamlConfiguration;
import pl.hypecode.logowanie.HypecodeLogowanie;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class DatabaseManager {

    private final HypecodeLogowanie plugin;
    private final File dataFile;
    private YamlConfiguration dataConfig;
    private final Map<UUID, String> playerPasswords; // UUID -> hashedPassword
    private final Map<String, UUID> playerNameUUIDs; // playerName.toLowerCase() -> UUID (do ochrony nicku)

    public DatabaseManager(HypecodeLogowanie plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "playerdata.yml");
        this.playerPasswords = new ConcurrentHashMap<>();
        this.playerNameUUIDs = new ConcurrentHashMap<>();
        loadData();
    }

    /**
     * Ładuje dane graczy z pliku YAML.
     */
    private void loadData() {
        if (!dataFile.exists()) {
            try {
                dataFile.getParentFile().mkdirs(); // Tworzy foldery, jeśli nie istnieją
                dataFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Nie można utworzyć pliku playerdata.yml: " + e.getMessage());
            }
        }

        dataConfig = YamlConfiguration.loadConfiguration(dataFile);

        if (dataConfig.isConfigurationSection("players")) {
            for (String uuidString : dataConfig.getConfigurationSection("players").getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(uuidString);
                    String hashedPassword = dataConfig.getString("players." + uuidString + ".password");
                    String playerName = dataConfig.getString("players." + uuidString + ".name");

                    if (hashedPassword != null) {
                        playerPasswords.put(uuid, hashedPassword);
                    }
                    if (playerName != null) {
                        playerNameUUIDs.put(playerName.toLowerCase(), uuid);
                    }

                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Nieprawidłowy format UUID w playerdata.yml: " + uuidString);
                }
            }
        }
        plugin.getLogger().info("Załadowano " + playerPasswords.size() + " kont graczy z pliku playerdata.yml.");
    }

    /**
     * Zapisuje dane graczy do pliku YAML.
     */
    public void saveData() {
        // Wyczyść istniejące dane, aby zapisać aktualny stan
        dataConfig.set("players", null);

        for (Map.Entry<UUID, String> entry : playerPasswords.entrySet()) {
            UUID uuid = entry.getKey();
            String hashedPassword = entry.getValue();
            // Próbujemy odzyskać nazwę gracza, jeśli jest dostępna
            String playerName = null;
            for (Map.Entry<String, UUID> nameEntry : playerNameUUIDs.entrySet()) {
                if (nameEntry.getValue().equals(uuid)) {
                    playerName = nameEntry.getKey();
                    break;
                }
            }
            dataConfig.set("players." + uuid.toString() + ".password", hashedPassword);
            if (playerName != null) {
                dataConfig.set("players." + uuid.toString() + ".name", playerName);
            }
        }

        try {
            dataConfig.save(dataFile);
            plugin.getLogger().info("Zapisano dane " + playerPasswords.size() + " graczy do pliku playerdata.yml.");
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Nie można zapisać pliku playerdata.yml: " + e.getMessage());
        }
    }

    /**
     * Sprawdza, czy gracz jest zarejestrowany.
     * @param uuid UUID gracza.
     * @return true, jeśli gracz jest zarejestrowany, w przeciwnym razie false.
     */
    public boolean isRegistered(UUID uuid) {
        return playerPasswords.containsKey(uuid);
    }

    /**
     * Rejestruje gracza w bazie danych.
     * @param uuid UUID gracza.
     * @param playerName Nazwa gracza.
     * @param hashedPassword Zaszyfrowane hasło.
     */
    public void registerPlayer(UUID uuid, String playerName, String hashedPassword) {
        playerPasswords.put(uuid, hashedPassword);
        playerNameUUIDs.put(playerName.toLowerCase(), uuid);
        saveData(); // Zapisz od razu po rejestracji
    }

    /**
     * Pobiera zaszyfrowane hasło dla gracza.
     * @param uuid UUID gracza.
     * @return Zaszyfrowane hasło lub null, jeśli gracz nie jest zarejestrowany.
     */
    public String getHashedPassword(UUID uuid) {
        return playerPasswords.get(uuid);
    }

    /**
     * Sprawdza, czy istnieje zarejestrowany gracz z danym nickiem (case-insensitive).
     * @param playerName Nick gracza.
     * @return UUID gracza, jeśli istnieje, w przeciwnym razie null.
     */
    public UUID getUUIDByPlayerName(String playerName) {
        return playerNameUUIDs.get(playerName.toLowerCase());
    }

    /**
     * Aktualizuje nazwę gracza w mapie playerNameUUIDs. Używane w przypadku, gdy premium gracz przejmuje nick non-premium.
     * @param newUUID Nowe UUID gracza (premium).
     * @param newPlayerName Nowa nazwa gracza (premium).
     * @param oldUUID Stare UUID gracza (cracked), jeśli istnieje.
     */
    public void updatePlayerNameMapping(UUID newUUID, String newPlayerName, UUID oldUUID) {
        String lowerCaseName = newPlayerName.toLowerCase();

        // Usuń stare mapowanie, jeśli istniało i było inne
        if (oldUUID != null && !oldUUID.equals(newUUID)) {
            playerNameUUIDs.remove(lowerCaseName, oldUUID);
        }

        // Dodaj/zaktualizuj nowe mapowanie
        playerNameUUIDs.put(lowerCaseName, newUUID);
    }

    // Implementacja MySQL byłaby tutaj, bazując na konfiguracji pluginu
    // Na potrzeby tego zadania używamy tylko YAML
}
