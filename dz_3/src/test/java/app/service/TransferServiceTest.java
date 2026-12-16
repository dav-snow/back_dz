package app.service;

import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import app.domain.Slot;
import app.repository.CharacterRepository;
import app.repository.GameItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Операция передачи предмета на уровне правил: моки репозиториев, без Spring.
 */
@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private CharacterRepository characters;

    @Mock
    private GameItemRepository items;

    private GameService service;

    @BeforeEach
    void setUp() {
        service = new GameService(characters, items);
    }

    @Test
    void transfersWornItemToCompatibleCharacter() {
        Character from = new Character("Artur", CharacterKind.WARRIOR);
        Character to = new Character("Lancelot", CharacterKind.WARRIOR);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        sword.equipTo(from, Slot.WEAPON);
        from.getItems().add(sword);
        when(characters.findByIdForUpdate(from.getId())).thenReturn(Optional.of(from));
        when(characters.findByIdForUpdate(to.getId())).thenReturn(Optional.of(to));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        TransferResult result = service.transferItem(
                from.getId().toString(), sword.getId().toString(), to.getId().toString());

        assertThat(sword.getOwner()).isSameAs(to);
        assertThat(from.getItems()).isEmpty();
        assertThat(to.getItems()).containsExactly(sword);
        assertThat(result.from()).isSameAs(from);
        assertThat(result.to()).isSameAs(to);
    }

    @Test
    void rejectsTransferToSelf() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);

        assertThatThrownBy(() -> service.transferItem(
                warrior.getId().toString(), warrior.getId().toString(), warrior.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("самому себе");
    }

    @Test
    void rejectsFreeItem() {
        Character from = new Character("Artur", CharacterKind.WARRIOR);
        Character to = new Character("Lancelot", CharacterKind.WARRIOR);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        when(characters.findByIdForUpdate(from.getId())).thenReturn(Optional.of(from));
        when(characters.findByIdForUpdate(to.getId())).thenReturn(Optional.of(to));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.transferItem(
                from.getId().toString(), sword.getId().toString(), to.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не надет");
    }

    @Test
    void rejectsIncompatibleTargetClass() {
        Character from = new Character("Artur", CharacterKind.WARRIOR);
        Character mage = new Character("Merlin", CharacterKind.MAGE);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        sword.equipTo(from, Slot.WEAPON);
        from.getItems().add(sword);
        when(characters.findByIdForUpdate(from.getId())).thenReturn(Optional.of(from));
        when(characters.findByIdForUpdate(mage.getId())).thenReturn(Optional.of(mage));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.transferItem(
                from.getId().toString(), sword.getId().toString(), mage.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не может использовать");

        // Снятие с отправителя уже сброшено в базу (flush) до проверки получателя.
        verify(items).flush();
    }

    @Test
    void rejectsBusyTargetSlot() {
        Character from = new Character("Artur", CharacterKind.WARRIOR);
        Character to = new Character("Lancelot", CharacterKind.WARRIOR);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        sword.equipTo(from, Slot.WEAPON);
        from.getItems().add(sword);
        GameItem otherSword = new GameItem("Other sword", ItemKind.SWORD, ItemRarity.RARE, 15);
        otherSword.equipTo(to, Slot.WEAPON);
        to.getItems().add(otherSword);
        when(characters.findByIdForUpdate(from.getId())).thenReturn(Optional.of(from));
        when(characters.findByIdForUpdate(to.getId())).thenReturn(Optional.of(to));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.transferItem(
                from.getId().toString(), sword.getId().toString(), to.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("занят");
    }
}
