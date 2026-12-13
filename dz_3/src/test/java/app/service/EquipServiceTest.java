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
import app.web.dto.CharacterResponse;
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
 * Правила экипировки без Spring-контекста: репозитории — мок-объекты.
 */
@ExtendWith(MockitoExtension.class)
class EquipServiceTest {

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
    void equipsCompatibleItemAndReturnsUpdatedCharacter() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        when(characters.findById(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findById(sword.getId())).thenReturn(Optional.of(sword));

        CharacterResponse response = service.equip(warrior.getId().toString(), sword.getId().toString());

        assertThat(sword.getOwner()).isSameAs(warrior);
        assertThat(sword.getEquippedSlot()).isEqualTo(Slot.WEAPON);
        assertThat(response.equipped()).containsEntry("WEAPON", sword.getId().toString());
    }

    @Test
    void rejectsPotion() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        GameItem potion = new GameItem("Potion", ItemKind.POTION, ItemRarity.COMMON, 20);
        when(characters.findById(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findById(potion.getId())).thenReturn(Optional.of(potion));

        assertThatThrownBy(() -> service.equip(warrior.getId().toString(), potion.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Зелья нельзя экипировать");
    }

    @Test
    void rejectsIncompatibleClass() {
        Character mage = new Character("Merlin", CharacterKind.MAGE);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        when(characters.findById(mage.getId())).thenReturn(Optional.of(mage));
        when(items.findById(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.equip(mage.getId().toString(), sword.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не может использовать");
    }

    @Test
    void rejectsBusySlot() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        GameItem equipped = new GameItem("Old sword", ItemKind.SWORD, ItemRarity.COMMON, 5);
        equipped.equipTo(warrior, Slot.WEAPON);
        warrior.getItems().add(equipped);
        GameItem newSword = new GameItem("New sword", ItemKind.SWORD, ItemRarity.RARE, 15);
        when(characters.findById(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findById(newSword.getId())).thenReturn(Optional.of(newSword));

        assertThatThrownBy(() -> service.equip(warrior.getId().toString(), newSword.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("уже занят");
    }

    @Test
    void rejectsItemWornByAnotherCharacter() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        Character other = new Character("Lancelot", CharacterKind.WARRIOR);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        sword.equipTo(other, Slot.WEAPON);
        when(characters.findById(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findById(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.equip(warrior.getId().toString(), sword.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("уже экипирован");
    }

    @Test
    void reportsMissingCharacter() {
        when(characters.findById(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.equip(java.util.UUID.randomUUID().toString(),
                java.util.UUID.randomUUID().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Персонаж не найден");
    }

    @Test
    void reportsMissingItem() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        when(characters.findById(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findById(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.equip(warrior.getId().toString(),
                java.util.UUID.randomUUID().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Предмет не найден");
    }
}
