package app.service;

import app.domain.AppUser;
import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import app.domain.Role;
import app.domain.Slot;
import app.repository.CharacterRepository;
import app.repository.GameItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Правила экипировки без Spring-контекста: репозитории — мок-объекты.
 */
@ExtendWith(MockitoExtension.class)
class EquipServiceTest {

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
    void equipsCompatibleItem() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        Character result = service.equip(actor, warrior.getId().toString(), sword.getId().toString());

        assertThat(sword.getWearer()).isSameAs(warrior);
        assertThat(sword.getEquippedSlot()).isEqualTo(Slot.WEAPON);
        assertThat(result.getItems()).containsExactly(sword);
    }

    @Test
    void rejectsPotion() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        GameItem potion = new GameItem("Potion", ItemKind.POTION, ItemRarity.COMMON, 20, actor);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(potion.getId())).thenReturn(Optional.of(potion));

        assertThatThrownBy(() -> service.equip(actor, warrior.getId().toString(), potion.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Зелья нельзя экипировать");
    }

    @Test
    void rejectsIncompatibleClass() {
        Character mage = new Character("Merlin", CharacterKind.MAGE, actor);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        when(characters.findByIdForUpdate(mage.getId())).thenReturn(Optional.of(mage));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.equip(actor, mage.getId().toString(), sword.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не может использовать");
    }

    @Test
    void rejectsBusySlot() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        GameItem equipped = new GameItem("Old sword", ItemKind.SWORD, ItemRarity.COMMON, 5, actor);
        equipped.equipTo(warrior);
        warrior.getItems().add(equipped);
        GameItem newSword = new GameItem("New sword", ItemKind.SWORD, ItemRarity.RARE, 15, actor);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(newSword.getId())).thenReturn(Optional.of(newSword));

        assertThatThrownBy(() -> service.equip(actor, warrior.getId().toString(), newSword.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("уже занят");
    }

    @Test
    void rejectsItemWornByAnotherCharacter() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        Character other = new Character("Lancelot", CharacterKind.WARRIOR, actor);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        sword.equipTo(other);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.equip(actor, warrior.getId().toString(), sword.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("уже экипирован");
    }

    @Test
    void reportsMissingCharacter() {
        when(characters.findByIdForUpdate(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.equip(actor, UUID.randomUUID().toString(),
                UUID.randomUUID().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Персонаж не найден");
    }

    @Test
    void reportsMissingItem() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.equip(actor, warrior.getId().toString(),
                UUID.randomUUID().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Предмет не найден");
    }
}
