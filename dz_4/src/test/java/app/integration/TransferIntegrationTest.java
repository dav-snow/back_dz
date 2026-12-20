package app.integration;

import app.domain.GameException;
import app.domain.GameItem;
import app.domain.Slot;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Передача предмета — операция над двумя связанными объектами. Главное здесь:
 * если что-то пошло не так, база остаётся в прежнем состоянии, ни один из
 * персонажей не меняется. Откат проверяется после реального UPDATE в базу.
 */
class TransferIntegrationTest extends DatabaseTest {

    @Test
    void transfersWornItemBetweenCharacters() {
        var from = createCharacter("Artur", "WARRIOR");
        var to = createCharacter("Lancelot", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(from.getId().toString(), sword.getId().toString());

        var result = service.transferItem(
                currentUser, from.getId().toString(), sword.getId().toString(), to.getId().toString());

        assertThat(result.from().getItems()).isEmpty();
        assertThat(result.to().getItems()).extracting(GameItem::getId).containsExactly(sword.getId());

        var stored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(stored.getWearer().getId()).isEqualTo(to.getId());
        assertThat(stored.getEquippedSlot()).isEqualTo(Slot.WEAPON);

        var fromStored = characterRepository.findById(from.getId()).orElseThrow();
        assertThat(fromStored.getItems()).isEmpty();
    }

    @Test
    void incompatibleTargetRollsBackAfterActualDatabaseUpdate() {
        var from = createCharacter("Artur", "WARRIOR");
        var mage = createCharacter("Merlin", "MAGE");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(from.getId().toString(), sword.getId().toString());
        QueryCounter.reset();

        assertThatThrownBy(() -> service.transferItem(
                currentUser, from.getId().toString(), sword.getId().toString(), mage.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не может использовать");

        // Снятие предмета уже было отправлено в базу (flush до проверки получателя)...
        assertThat(QueryCounter.statements())
                .anyMatch(sql -> sql.matches("(?is)^\\s*update\\s+(?:\\w+\\.)?game_items\\s+set\\s+.*"));
        // ...но транзакция откатилась: предмет снова на отправителе.
        var stored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(stored.getWearer().getId()).isEqualTo(from.getId());
        assertThat(stored.getEquippedSlot()).isEqualTo(Slot.WEAPON);

        var fromStored = characterRepository.findById(from.getId()).orElseThrow();
        assertThat(fromStored.getItems())
                .extracting(GameItem::getId)
                .containsExactly(sword.getId());
        var mageStored = characterRepository.findById(mage.getId()).orElseThrow();
        assertThat(mageStored.getItems()).isEmpty();
    }

    @Test
    void busyTargetSlotRollsBackTransfer() {
        var from = createCharacter("Artur", "WARRIOR");
        var to = createCharacter("Lancelot", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        var otherSword = createItem("Other sword", "SWORD", "RARE", 15);
        equip(from.getId().toString(), sword.getId().toString());
        equip(to.getId().toString(), otherSword.getId().toString());

        assertThatThrownBy(() -> service.transferItem(
                currentUser, from.getId().toString(), sword.getId().toString(), to.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("занят");

        var stored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(stored.getWearer().getId()).isEqualTo(from.getId());
        var toStored = characterRepository.findById(to.getId()).orElseThrow();
        assertThat(toStored.getItems())
                .extracting(GameItem::getId)
                .containsExactly(otherSword.getId());
    }

    @Test
    void freeItemCannotBeTransferred() {
        var from = createCharacter("Artur", "WARRIOR");
        var to = createCharacter("Lancelot", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);

        assertThatThrownBy(() -> service.transferItem(
                currentUser, from.getId().toString(), sword.getId().toString(), to.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не надет");

        var stored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(stored.getWearer()).isNull();
    }

    @Test
    void transferToSelfIsRejected() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.getId().toString(), sword.getId().toString());

        assertThatThrownBy(() -> service.transferItem(
                currentUser, warrior.getId().toString(), sword.getId().toString(), warrior.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("самому себе");

        var stored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(stored.getWearer().getId()).isEqualTo(warrior.getId());
    }
}
