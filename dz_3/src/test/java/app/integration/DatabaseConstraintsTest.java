package app.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ограничения схемы — последняя линия обороны: даже если сервис пропустит
 * ошибку, база не даст сослаться на несуществующий ресурс или занять слот
 * дважды.
 */
class DatabaseConstraintsTest extends DatabaseTest {

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;

    @BeforeEach
    void createJdbc() {
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void databaseRejectsDanglingOwnerReference() {
        UUID ghostOwner = UUID.randomUUID();

        assertThatThrownBy(() -> insertItem(UUID.randomUUID(), ghostOwner, "WEAPON"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseRejectsOwnerAndSlotMismatch() {
        var warrior = createCharacter("Artur", "WARRIOR");

        assertThatThrownBy(() -> insertItem(UUID.randomUUID(), UUID.fromString(warrior.id()), null))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseRejectsTwoItemsInOneSlot() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.id(), sword.id());

        assertThatThrownBy(() -> insertItem(UUID.randomUUID(), UUID.fromString(warrior.id()), "WEAPON"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseAcceptsSecondSlotForSameCharacter() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.id(), sword.id());

        assertThatCode(() -> insertItem(UUID.randomUUID(), UUID.fromString(warrior.id()), "ARMOR"))
                .doesNotThrowAnyException();
    }

    private void insertItem(UUID itemId, UUID ownerId, String slot) {
        jdbc.update("""
                        insert into game_items
                            (id, name, kind, rarity, power, owner_character_id, equipped_slot, version)
                        values (?, ?, 'SWORD', 'COMMON', 1, ?, ?, 0)
                        """,
                itemId, "Database item", ownerId, slot);
    }
}
