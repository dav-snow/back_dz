package app.integration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверка пункта 4 ТЗ: обновление существующей установки не теряет данные.
 * Накатываем только V1, кладём «старые» строки, затем доводим схему до
 * последней версии и смотрим, что строки на месте, а новые колонки заполнены
 * значениями по умолчанию.
 */
class FlywayMigrationTest {

    private static final String URL = System.getenv().getOrDefault(
            "TEST_DB_URL", "jdbc:postgresql://localhost:5433/game_test");
    private static final String USER = System.getenv().getOrDefault("TEST_DB_USER", "game");
    private static final String PASSWORD = System.getenv().getOrDefault("TEST_DB_PASSWORD", "game");
    private static final String SCHEMA = "migration_upgrade_check";

    @AfterEach
    void dropSchema() throws SQLException {
        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement statement = connection.createStatement()) {
            statement.execute("drop schema if exists " + SCHEMA + " cascade");
        }
    }

    @Test
    void upgradeKeepsRowsInsertedOnPreviousSchemaVersion() throws Exception {
        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement statement = connection.createStatement()) {
            statement.execute("drop schema if exists " + SCHEMA + " cascade");
            statement.execute("create schema " + SCHEMA);
        }

        migrateTo("1");

        UUID characterId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD)) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("set search_path to " + SCHEMA);
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "insert into characters (id, name, kind, hp) values (?, ?, 'WARRIOR', 100)")) {
                insert.setObject(1, characterId);
                insert.setString(2, "Legacy hero");
                insert.executeUpdate();
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "insert into game_items (id, name, kind, rarity, power) values (?, ?, 'SWORD', 'COMMON', 7)")) {
                insert.setObject(1, itemId);
                insert.setString(2, "Legacy sword");
                insert.executeUpdate();
            }
        }

        migrateTo(null);

        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "select name, hp, level from " + SCHEMA + ".characters where id = '" + characterId + "'")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString("name")).isEqualTo("Legacy hero");
            assertThat(rows.getInt("hp")).isEqualTo(100);
            assertThat(rows.getInt("level")).isEqualTo(1);
        }
        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "select name, power, owner_character_id, equipped_slot "
                             + "from " + SCHEMA + ".game_items where id = '" + itemId + "'")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString("name")).isEqualTo("Legacy sword");
            assertThat(rows.getInt("power")).isEqualTo(7);
            assertThat(rows.getObject("owner_character_id")).isNull();
            assertThat(rows.getString("equipped_slot")).isNull();
        }
    }

    private void migrateTo(String version) {
        var configuration = Flyway.configure()
                .dataSource(URL, USER, PASSWORD)
                .schemas(SCHEMA)
                .defaultSchema(SCHEMA)
                .locations("classpath:db/migration");
        if (version != null) {
            configuration.target(MigrationVersion.fromVersion(version));
        }
        configuration.load().migrate();
    }
}
