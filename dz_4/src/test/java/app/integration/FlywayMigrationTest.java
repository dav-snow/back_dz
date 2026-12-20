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
 * Обновление базы ДЗ-3 сохраняет персонажа, его уровень и экипировку.
 * Проверяем также назначение владельца и отзыв стандартного пароля из V4.
 */
class FlywayMigrationTest {

    private static final String URL = System.getenv().getOrDefault(
            "TEST_DB_URL", "jdbc:postgresql://localhost:5433/game_test");
    private static final String USER = System.getenv().getOrDefault("TEST_DB_USER", "game");
    private static final String PASSWORD = System.getenv().getOrDefault("TEST_DB_PASSWORD", "game");
    private static final String SCHEMA = "migration_upgrade_check";
    private static final UUID BUILT_IN_ADMIN_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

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

        migrateTo("3");

        UUID characterId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD)) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("set search_path to " + SCHEMA);
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "insert into characters (id, name, kind, hp, level) values (?, ?, 'WARRIOR', 65, 7)")) {
                insert.setObject(1, characterId);
                insert.setString(2, "Legacy hero");
                insert.executeUpdate();
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "insert into game_items (id, name, kind, rarity, power, owner_character_id) "
                            + "values (?, ?, 'SWORD', 'COMMON', 7, ?)")) {
                insert.setObject(1, itemId);
                insert.setString(2, "Legacy sword");
                insert.setObject(3, characterId);
                insert.executeUpdate();
            }
        }

        migrateTo(null);

        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "select name, hp, level, owner_user_id from " + SCHEMA + ".characters where id = '" + characterId + "'")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString("name")).isEqualTo("Legacy hero");
            assertThat(rows.getInt("hp")).isEqualTo(65);
            assertThat(rows.getInt("level")).isEqualTo(7);
            // Старые персонажи переходят встроенному администратору V4.
            assertThat(rows.getObject("owner_user_id")).isEqualTo(BUILT_IN_ADMIN_ID);
        }
        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "select name, power, owner_character_id, equipped_slot, owner_user_id "
                             + "from " + SCHEMA + ".game_items where id = '" + itemId + "'")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString("name")).isEqualTo("Legacy sword");
            assertThat(rows.getInt("power")).isEqualTo(7);
            assertThat(rows.getObject("owner_character_id")).isEqualTo(characterId);
            assertThat(rows.getString("equipped_slot")).isEqualTo("WEAPON");
            assertThat(rows.getObject("owner_user_id")).isEqualTo(BUILT_IN_ADMIN_ID);
        }
        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "select username, role, enabled, password_hash from " + SCHEMA + ".app_users where id = '"
                             + BUILT_IN_ADMIN_ID + "'")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getString("username")).isEqualTo("admin");
            assertThat(rows.getString("role")).isEqualTo("ADMIN");
            assertThat(rows.getBoolean("enabled")).isFalse();
            assertThat(rows.getString("password_hash")).isEqualTo("!");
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
