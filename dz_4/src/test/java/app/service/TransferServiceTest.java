package app.service;

import app.domain.AppUser;
import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import app.domain.Role;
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
    private AppUser actor;

    @BeforeEach
    void setUp() {
        service = new GameService(characters, items);
        actor = new AppUser("alice", "hash", Role.USER);
    }

    @Test
    void transfersWornItemToCompatibleCharacter() {
        Character from = new Character("Artur", CharacterKind.WARRIOR, actor);
        Character to = new Character("Lancelot", CharacterKind.WARRIOR, actor);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        sword.equipTo(from);
        from.getItems().add(sword);
        when(characters.findByIdForUpdate(from.getId())).thenReturn(Optional.of(from));
        when(characters.findByIdForUpdate(to.getId())).thenReturn(Optional.of(to));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        TransferResult result = service.transferItem(
                actor, from.getId().toString(), sword.getId().toString(), to.getId().toString());

        assertThat(sword.getWearer()).isSameAs(to);
        assertThat(from.getItems()).isEmpty();
        assertThat(to.getItems()).containsExactly(sword);
        assertThat(result.from()).isSameAs(from);
        assertThat(result.to()).isSameAs(to);
    }

    @Test
    void rejectsTransferToSelf() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);

        assertThatThrownBy(() -> service.transferItem(
                actor, warrior.getId().toString(), warrior.getId().toString(), warrior.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("самому себе");
    }

    @Test
    void rejectsFreeItem() {
        Character from = new Character("Artur", CharacterKind.WARRIOR, actor);
        Character to = new Character("Lancelot", CharacterKind.WARRIOR, actor);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        when(characters.findByIdForUpdate(from.getId())).thenReturn(Optional.of(from));
        when(characters.findByIdForUpdate(to.getId())).thenReturn(Optional.of(to));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.transferItem(
                actor, from.getId().toString(), sword.getId().toString(), to.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не надет");
    }

    @Test
    void rejectsIncompatibleTargetClass() {
        Character from = new Character("Artur", CharacterKind.WARRIOR, actor);
        Character mage = new Character("Merlin", CharacterKind.MAGE, actor);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        sword.equipTo(from);
        from.getItems().add(sword);
        when(characters.findByIdForUpdate(from.getId())).thenReturn(Optional.of(from));
        when(characters.findByIdForUpdate(mage.getId())).thenReturn(Optional.of(mage));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.transferItem(
                actor, from.getId().toString(), sword.getId().toString(), mage.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не может использовать");

        // Снятие с отправителя уже сброшено в базу (flush) до проверки получателя.
        verify(items).flush();
    }

    @Test
    void rejectsBusyTargetSlot() {
        Character from = new Character("Artur", CharacterKind.WARRIOR, actor);
        Character to = new Character("Lancelot", CharacterKind.WARRIOR, actor);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        sword.equipTo(from);
        from.getItems().add(sword);
        GameItem otherSword = new GameItem("Other sword", ItemKind.SWORD, ItemRarity.RARE, 15, actor);
        otherSword.equipTo(to);
        to.getItems().add(otherSword);
        when(characters.findByIdForUpdate(from.getId())).thenReturn(Optional.of(from));
        when(characters.findByIdForUpdate(to.getId())).thenReturn(Optional.of(to));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.transferItem(
                actor, from.getId().toString(), sword.getId().toString(), to.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("занят");
    }
}
