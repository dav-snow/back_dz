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
import app.web.dto.TransferResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
        when(characters.findById(from.getId())).thenReturn(Optional.of(from));
        when(characters.findById(to.getId())).thenReturn(Optional.of(to));
        when(items.findById(sword.getId())).thenReturn(Optional.of(sword));

        TransferResponse response = service.transferItem(
                from.getId().toString(), sword.getId().toString(), to.getId().toString());

        assertThat(sword.getOwner()).isSameAs(to);
        assertThat(from.getItems()).isEmpty();
        assertThat(to.getItems()).containsExactly(sword);
        assertThat(response.from().equipped()).isEmpty();
        assertThat(response.to().equipped()).containsEntry("WEAPON", sword.getId().toString());
    }

    @Test
    void rejectsTransferToSelf() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        sword.equipTo(warrior, Slot.WEAPON);
        when(characters.findById(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findById(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.transferItem(
                warrior.getId().toString(), sword.getId().toString(), warrior.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("самому себе");
    }

    @Test
    void rejectsFreeItem() {
        Character from = new Character("Artur", CharacterKind.WARRIOR);
        Character to = new Character("Lancelot", CharacterKind.WARRIOR);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        when(characters.findById(from.getId())).thenReturn(Optional.of(from));
        when(characters.findById(to.getId())).thenReturn(Optional.of(to));
        when(items.findById(sword.getId())).thenReturn(Optional.of(sword));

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
        when(characters.findById(from.getId())).thenReturn(Optional.of(from));
        when(characters.findById(mage.getId())).thenReturn(Optional.of(mage));
        when(items.findById(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.transferItem(
                from.getId().toString(), sword.getId().toString(), mage.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не может использовать");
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
        when(characters.findById(from.getId())).thenReturn(Optional.of(from));
        when(characters.findById(to.getId())).thenReturn(Optional.of(to));
        when(items.findById(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.transferItem(
                from.getId().toString(), sword.getId().toString(), to.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("занят");
    }
}
