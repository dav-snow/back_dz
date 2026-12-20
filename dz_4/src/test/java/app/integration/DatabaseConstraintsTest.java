package app.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ограничения схемы — последняя линия обороны. Слот генерируется базой из
 * владельца-персонажа и типа предмета, владелец-пользователь обязателен, а
 * удаление пользователя каскадом удаляет его ресурсы.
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
        assertThatThrownBy(() -> insertItem(UUID.randomUUID(), UUID.randomUUID(), "SWORD"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void itemCannotBeEquippedOnAnotherUsersCharacter() {
        var other = registerUser("other");
        var warrior = createCharacter(other, "Artur", "WARRIOR");
        UUID swordId = UUID.randomUUID();

        assertThatThrownBy(() -> insertItem(swordId, warrior.getId(), "SWORD"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(itemRepository.findById(swordId)).isEmpty();
    }

    @Test
    void equippedItemCannotChangeOwnerIndependentlyOfCharacter() {
        var other = registerUser("other");
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.getId().toString(), sword.getId().toString());

        assertThatThrownBy(() -> jdbc.update("update game_items set owner_user_id = ? where id = ?",
                other.getId(), sword.getId())).isInstanceOf(DataIntegrityViolationException.class);
        var unchanged = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(unchanged.getOwner().getId()).isEqualTo(currentUser.getId());
        assertThat(unchanged.getWearer().getId()).isEqualTo(warrior.getId());
    }

    @Test
    void databaseDerivesSlotFromOwnerAndKind() {
        var warrior = createCharacter("Artur", "WARRIOR");
        UUID itemId = UUID.randomUUID();

        insertItem(itemId, warrior.getId(), "SWORD");

        String slot = jdbc.queryForObject(
                "select equipped_slot from game_items where id = ?", String.class, itemId);
        assertThat(slot).isEqualTo("WEAPON");
    }

    @Test
    void databaseRejectsManuallyWrittenSlot() {
        var warrior = createCharacter("Artur", "WARRIOR");

        assertThatThrownBy(() -> jdbc.update("""
                        insert into game_items
                            (id, name, kind, rarity, power, owner_character_id, owner_user_id, equipped_slot, version)
                        values (?, 'Manual slot', 'SWORD', 'COMMON', 1, ?, ?, 'ARMOR', 0)
                        """,
                UUID.randomUUID(), warrior.getId(), currentUser.getId()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseRejectsTwoItemsInOneSlot() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.getId().toString(), sword.getId().toString());

        assertThatThrownBy(() -> insertItem(UUID.randomUUID(), warrior.getId(), "SWORD"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseAcceptsSecondSlotForSameCharacter() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.getId().toString(), sword.getId().toString());
        UUID plateId = UUID.randomUUID();

        assertThatCode(() -> insertItem(plateId, warrior.getId(), "PLATE"))
                .doesNotThrowAnyException();
        String slot = jdbc.queryForObject(
                "select equipped_slot from game_items where id = ?", String.class, plateId);
        assertThat(slot).isEqualTo("ARMOR");
    }

    @Test
    void databaseRejectsOwnerForPotion() {
        var warrior = createCharacter("Artur", "WARRIOR");

        assertThatThrownBy(() -> insertItem(UUID.randomUUID(), warrior.getId(), "POTION"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void deletingCharacterDirectlyInSqlFreesItemsWithoutBreakingConstraint() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.getId().toString(), sword.getId().toString());

        // Раньше ON DELETE SET NULL оставлял equipped_slot непустым и падал на
        // game_items_owner_slot_together. Теперь слот генерируется и обнуляется сам.
        jdbc.update("delete from characters where id = ?", warrior.getId());

        var stored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(stored.getWearer()).isNull();
        assertThat(stored.getEquippedSlot()).isNull();
        assertThat(stored.getOwner().getId()).isEqualTo(currentUser.getId());
        assertThat(characterRepository.findById(warrior.getId())).isEmpty();
    }

    @Test
    void deletingUserDirectlyInSqlCascadesCharactersAndItems() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.getId().toString(), sword.getId().toString());

        jdbc.update("delete from app_users where id = ?", currentUser.getId());

        assertThat(characterRepository.findById(warrior.getId())).isEmpty();
        assertThat(itemRepository.findById(sword.getId())).isEmpty();
        assertThat(userRepository.findById(currentUser.getId())).isEmpty();
    }

    @Test
    void databaseRejectsDuplicateUsernameIgnoringCase() {
        assertThatThrownBy(() -> jdbc.update("""
                        insert into app_users (id, username, password_hash, role)
                        values (?, upper(?), 'hash', 'USER')
                        """,
                UUID.randomUUID(), currentUser.getUsername()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseRequiresOwnerForCharactersAndItems() {
        assertThatThrownBy(() -> jdbc.update("""
                        insert into characters (id, name, kind, hp)
                        values (?, 'No owner', 'WARRIOR', 100)
                        """,
                UUID.randomUUID()))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("""
                        insert into game_items (id, name, kind, rarity, power)
                        values (?, 'No owner', 'SWORD', 'COMMON', 1)
                        """,
                UUID.randomUUID()))
                .isInstanceOf(DataAccessException.class);
    }

    private void insertItem(UUID itemId, UUID ownerCharacterId, String kind) {
        jdbc.update("""
                        insert into game_items
                            (id, name, kind, rarity, power, owner_character_id, owner_user_id, version)
                        values (?, ?, ?, 'COMMON', 1, ?, ?, 0)
                        """,
                itemId, "Database item", kind, ownerCharacterId, currentUser.getId());
    }
}
