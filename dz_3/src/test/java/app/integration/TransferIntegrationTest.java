package app.integration;

import app.domain.GameException;
import app.domain.GameItem;
import app.domain.Slot;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Передача предмета — операция над двумя связанными объектами. Главное здесь:
 * если что-то пошло не так, база остаётся в прежнем состоянии, ни один из
 * персонажей не меняется.
 */
class TransferIntegrationTest extends DatabaseTest {

    @Test
    void transfersWornItemBetweenCharacters() {
        var from = createCharacter("Artur", "WARRIOR");
        var to = createCharacter("Lancelot", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(from.id(), sword.id());

        var result = service.transferItem(from.id(), sword.id(), to.id());

        assertThat(result.from().equipped()).isEmpty();
        assertThat(result.to().equipped()).containsEntry("WEAPON", sword.id());

        var stored = itemRepository.findById(UUID.fromString(sword.id())).orElseThrow();
        assertThat(stored.getOwner().getId().toString()).isEqualTo(to.id());
        assertThat(stored.getEquippedSlot()).isEqualTo(Slot.WEAPON);

        var fromStored = characterRepository.findById(UUID.fromString(from.id())).orElseThrow();
        assertThat(fromStored.getItems()).isEmpty();
    }

    @Test
    void incompatibleTargetRollsBackUnequipFromSource() {
        var from = createCharacter("Artur", "WARRIOR");
        var mage = createCharacter("Merlin", "MAGE");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(from.id(), sword.id());

        assertThatThrownBy(() -> service.transferItem(from.id(), sword.id(), mage.id()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не может использовать");

        // Предмет уже был снят с отправителя внутри транзакции, но откат вернул всё.
        var stored = itemRepository.findById(UUID.fromString(sword.id())).orElseThrow();
        assertThat(stored.getOwner().getId().toString()).isEqualTo(from.id());
        assertThat(stored.getEquippedSlot()).isEqualTo(Slot.WEAPON);

        var fromStored = characterRepository.findById(UUID.fromString(from.id())).orElseThrow();
        assertThat(fromStored.getItems())
                .extracting(GameItem::getId)
                .containsExactly(UUID.fromString(sword.id()));
        var mageStored = characterRepository.findById(UUID.fromString(mage.id())).orElseThrow();
        assertThat(mageStored.getItems()).isEmpty();
    }

    @Test
    void busyTargetSlotRollsBackTransfer() {
        var from = createCharacter("Artur", "WARRIOR");
        var to = createCharacter("Lancelot", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        var otherSword = createItem("Other sword", "SWORD", "RARE", 15);
        equip(from.id(), sword.id());
        equip(to.id(), otherSword.id());

        assertThatThrownBy(() -> service.transferItem(from.id(), sword.id(), to.id()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("занят");

        var stored = itemRepository.findById(UUID.fromString(sword.id())).orElseThrow();
        assertThat(stored.getOwner().getId().toString()).isEqualTo(from.id());
        var toStored = characterRepository.findById(UUID.fromString(to.id())).orElseThrow();
        assertThat(toStored.getItems())
                .extracting(GameItem::getId)
                .containsExactly(UUID.fromString(otherSword.id()));
    }

    @Test
    void freeItemCannotBeTransferred() {
        var from = createCharacter("Artur", "WARRIOR");
        var to = createCharacter("Lancelot", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);

        assertThatThrownBy(() -> service.transferItem(from.id(), sword.id(), to.id()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не надет");

        var stored = itemRepository.findById(UUID.fromString(sword.id())).orElseThrow();
        assertThat(stored.getOwner()).isNull();
    }

    @Test
    void transferToSelfIsRejected() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.id(), sword.id());

        assertThatThrownBy(() -> service.transferItem(warrior.id(), sword.id(), warrior.id()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("самому себе");

        var stored = itemRepository.findById(UUID.fromString(sword.id())).orElseThrow();
        assertThat(stored.getOwner().getId().toString()).isEqualTo(warrior.id());
    }
}
