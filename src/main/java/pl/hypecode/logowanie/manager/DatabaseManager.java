package pl.hypecode.logowanie.manager;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.configuration.file.YamlConfiguration;
import pl.hypecode.logowanie.HypecodeLogowanie;

import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class DatabaseManager {

    private final HypecodeLogowanie plugin;
    private final Map<UUID, String> playerPasswords; // UUID -> hashedPassword
    private final Map<String, UUID> playerNameUUIDs; // playerName.toLowerCase() -> UUID (do ochrony nicku)

    // YAML specific
    private final File dataFile;
    private YamlConfiguration dataConfig;

    // MySQL specific
    private HikariDataSource dataSource;

    public DatabaseManager(HypecodeLogowanie plugin) {
        this.plugin = plugin;
        this.playerPasswords = new ConcurrentHashMap<>();
        this.playerNameUUIDs = new ConcurrentHashMap<>();

        String dbType = plugin.getDatabaseType().toUpperCase();

        if (dbType.equals("MYSQL")) {
            this.dataFile = null; // Nie używane dla MySQL
            setupMysql();
        } else { // Domyślnie YAML
            this.dataFile = new File(plugin.getDataFolder(), "playerdata.yml");
        }
        loadData();
    }

    private void setupMysql() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:mysql://" + plugin.getMysqlHost() + ":" + plugin.getMysqlPort() + "/" + plugin.getMysqlDatabase());
        config.setUsername(plugin.getMysqlUsername());
        config.setPassword(plugin.getMysqlPassword());
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        config.addDataSourceProperty("useSSL", String.valueOf(plugin.getMysqlUseSSL()));
        config.addDataSourceProperty("verifyServerCertificate", String.valueOf(plugin.getMysqlVerifyServerCertificate()));
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(2);
        config.setMaxLifetime(TimeUnit.MINUTES.toMillis(30)); // 30 minutes
        config.setConnectionTimeout(TimeUnit.SECONDS.toMillis(10)); // 10 seconds
        config.setLeakDetectionThreshold(TimeUnit.SECONDS.toMillis(5)); // 5 seconds

        try {
            this.dataSource = new HikariDataSource(config);
            createTables();
            plugin.getLogger().info("Połączono z bazą danych MySQL.");
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Nie można połączyć się z bazą danych MySQL: " + e.getMessage());
            this.dataSource = null; // Upewnij się, że dataSource jest null w przypadku błędu
        }
    }

    private void createTables() {
        if (dataSource == null) return;
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "CREATE TABLE IF NOT EXISTS `player_auth` (" +
                             "uuid VARCHAR(36) PRIMARY KEY," +
                             "player_name VARCHAR(16) NOT NULL," +
                             "password_hash VARCHAR(255) NOT NULL," +
                             "last_login TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
                             "INDEX (player_name)" +
                             ");")) {
            stmt.executeUpdate();
            plugin.getLogger().info("Tabela 'player_auth' została sprawdzona/utworzona.");
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Błąd podczas tworzenia tabel MySQL: " + e.getMessage());
        }
    }

    /**
     * Ładuje dane graczy z pliku YAML lub bazy danych MySQL.
     */
    private void loadData() {
        if (plugin.getDatabaseType().equalsIgnoreCase("MYSQL")) {
            loadDataFromMysql();
        } else { // YAML
            loadDataFromYaml();
        }
    }

    private void loadDataFromYaml() {
        if (!dataFile.exists()) {
            try {
                dataFile.getParentFile().mkdirs(); // Tworzy foldery, jeśli nie istnieją
                dataFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Nie można utworzyć pliku playerdata.yml: " + e.getMessage());
                return;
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

    private void loadDataFromMysql() {
        if (dataSource == null) return;
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT uuid, player_name, password_hash FROM player_auth");
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                UUID uuid = UUID.fromString(rs.getString("uuid"));
                String playerName = rs.getString("player_name");
                String passwordHash = rs.getString("password_hash");

                playerPasswords.put(uuid, passwordHash);
                playerNameUUIDs.put(playerName.toLowerCase(), uuid);
            }
            plugin.getLogger().info("Załadowano " + playerPasswords.size() + " kont graczy z bazy danych MySQL.");
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Błąd podczas ładowania danych z MySQL: " + e.getMessage());
        }
    }

    /**
     * Zapisuje dane graczy do pliku YAML lub bazy danych MySQL.
     */
    public void saveData() {
        if (plugin.getDatabaseType().equalsIgnoreCase("MYSQL")) {
            // MySQL zapisuje dane od razu po zmianie, nie potrzebuje metody saveData na końcu
            plugin.getLogger().fine("MySQL: Dane są zapisywane asynchronicznie, metoda saveData() pominięta.");
        } else { // YAML
            saveDataToYaml();
        }
    }

    private void saveDataToYaml() {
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

        if (plugin.getDatabaseType().equalsIgnoreCase("MYSQL")) {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
                try (Connection conn = dataSource.getConnection();
                     PreparedStatement stmt = conn.prepareStatement(
                             "INSERT INTO player_auth (uuid, player_name, password_hash) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE player_name = VALUES(player_name), password_hash = VALUES(password_hash)")) {
                    stmt.setString(1, uuid.toString());
                    stmt.setString(2, playerName);
                    stmt.setString(3, hashedPassword);
                    stmt.executeUpdate();
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.SEVERE, "Błąd podczas rejestracji gracza w MySQL: " + e.getMessage());
                }
            });
        } else { // YAML
            // Zapisz od razu po rejestracji, aby dane były spójne
            saveData();
        }
    }

    /**
     * Pobiera zaszyfrowane hasło dla gracza.
     * @param uuid UUID gracza.
     * @return Zaszyfrowane hasło lub null, jeśli gracz nie jest zarejestrowany.
     */
    public String getHashedPassword(UUID uuid) {
        String hashedPassword = playerPasswords.get(uuid);
        if (hashedPassword != null) {
            return hashedPassword;
        }

        if (plugin.getDatabaseType().equalsIgnoreCase("MYSQL")) {
            // Jeśli nie ma w pamięci, spróbuj pobrać z MySQL
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement stmt = conn.prepareStatement("SELECT password_hash FROM player_auth WHERE uuid = ?")) {
                stmt.setString(1, uuid.toString());
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        hashedPassword = rs.getString("password_hash");
                        playerPasswords.put(uuid, hashedPassword); // Dodaj do pamięci
                        return hashedPassword;
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Błąd podczas pobierania hasła z MySQL: " + e.getMessage());
            }
        }
        return null;
    }

    /**
     * Sprawdza, czy istnieje zarejestrowany gracz z danym nickiem (case-insensitive).
     * @param playerName Nick gracza.
     * @return UUID gracza, jeśli istnieje, w przeciwnym razie null.
     */
    public UUID getUUIDByPlayerName(String playerName) {
        // Najpierw sprawdź w pamięci
        UUID uuid = playerNameUUIDs.get(playerName.toLowerCase());
        if (uuid != null) {
            return uuid;
        }

        if (plugin.getDatabaseType().equalsIgnoreCase("MYSQL")) {
            // Jeśli nie ma w pamięci, spróbuj pobrać z MySQL
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement stmt = conn.prepareStatement("SELECT uuid FROM player_auth WHERE player_name = ?")) {
                stmt.setString(1, playerName);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        uuid = UUID.fromString(rs.getString("uuid"));
                        playerNameUUIDs.put(playerName.toLowerCase(), uuid); // Dodaj do pamięci
                        return uuid;
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Błąd podczas pobierania UUID po nazwie z MySQL: " + e.getMessage());
            }
        }
        return null;
    }

    /**
     * Usuwa gracza z bazy danych (używane do czyszczenia po przejęciu nicku przez gracza premium).
     * @param uuid UUID gracza do usunięcia.
     */
    public void deletePlayer(UUID uuid) {
        playerPasswords.remove(uuid);
        playerNameUUIDs.entrySet().removeIf(entry -> entry.getValue().equals(uuid));

        if (plugin.getDatabaseType().equalsIgnoreCase("MYSQL")) {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
                try (Connection conn = dataSource.getConnection();
                     PreparedStatement stmt = conn.prepareStatement("DELETE FROM player_auth WHERE uuid = ?")) {
                    stmt.setString(1, uuid.toString());
                    stmt.executeUpdate();
                    plugin.getLogger().info("Usunięto dane gracza " + uuid + " z MySQL.");
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.SEVERE, "Błąd podczas usuwania gracza z MySQL: " + e.getMessage());
                }
            });
        } else { // YAML
            saveData(); // Zapisz zmiany do pliku
        }
    }

    /**
     * Aktualizuje nazwę gracza w mapie playerNameUUIDs i w bazie danych.
     * Używane w przypadku, gdy premium gracz przejmuje nick non-premium, lub gdy cracked gracz zmienia nick (rzadkie, ale możliwe).
     * @param uuid UUID gracza.
     * @param newPlayerName Nowa nazwa gracza.
     */
    public void updatePlayerName(UUID uuid, String newPlayerName) {
        // Usuń stare mapowanie nazwy (jeśli istnieje) powiązane z tym UUID
        playerNameUUIDs.entrySet().removeIf(entry -> entry.getValue().equals(uuid));
        // Dodaj nowe mapowanie
        playerNameUUIDs.put(newPlayerName.toLowerCase(), uuid);

        if (plugin.getDatabaseType().equalsIgnoreCase("MYSQL")) {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
                try (Connection conn = dataSource.getConnection();
                     PreparedStatement stmt = conn.prepareStatement(
                             "UPDATE player_auth SET player_name = ? WHERE uuid = ?")) {
                    stmt.setString(1, newPlayerName);
                    stmt.setString(2, uuid.toString());
                    stmt.executeUpdate();
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.SEVERE, "Błąd podczas aktualizacji nazwy gracza w MySQL: " + e.getMessage());
                }
            });
        } else { // YAML
            saveData();
        }
    }
}
