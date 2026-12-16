package app.service;

import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Снятие предметов, урон и зелья — правила, не требующие Spring-контекста.
 */
@ExtendWith(MockitoExtension.class)
class CharacterActionsServiceTest {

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
    void unequipsItemAndFreesIt() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        sword.equipTo(warrior);
        warrior.getItems().add(sword);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        Character result = service.unequip(warrior.getId().toString(), "weapon");

        assertThat(sword.getOwner()).isNull();
        assertThat(sword.getEquippedSlot()).isNull();
        assertThat(result.getItems()).isEmpty();
    }

    @Test
    void rejectsUnequipOfEmptySlot() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));

        assertThatThrownBy(() -> service.unequip(warrior.getId().toString(), "weapon"))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("пуст");
    }

    @Test
    void rejectsUnequipWithUnknownSlot() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));

        assertThatThrownBy(() -> service.unequip(warrior.getId().toString(), "head"))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Неизвестный слот");
    }

    @Test
    void damagesCharacter() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));

        Character result = service.damage(warrior.getId().toString(), 30);

        assertThat(result.getHp()).isEqualTo(90);
    }

    @Test
    void rejectsDamageToDefeatedCharacter() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        warrior.takeDamage(1000);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));

        assertThatThrownBy(() -> service.damage(warrior.getId().toString(), 10))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("уже повержен");
    }

    @Test
    void rejectsDamageOutOfRange() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));

        assertThatThrownBy(() -> service.damage(warrior.getId().toString(), 0))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("amount");
        assertThatThrownBy(() -> service.damage(warrior.getId().toString(), null))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("amount");
    }

    @Test
    void potionHealsCharacterAndIsConsumed() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        warrior.takeDamage(80); // hp = 40 из 120
        GameItem potion = new GameItem("Potion", ItemKind.POTION, ItemRarity.COMMON, 40);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(potion.getId())).thenReturn(Optional.of(potion));

        Character result = service.useItem(warrior.getId().toString(), potion.getId().toString());

        assertThat(result.getHp()).isEqualTo(80);
        verify(items).delete(potion);
    }

    @Test
    void rejectsPotionAtFullHealth() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        GameItem potion = new GameItem("Potion", ItemKind.POTION, ItemRarity.COMMON, 40);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(potion.getId())).thenReturn(Optional.of(potion));

        assertThatThrownBy(() -> service.useItem(warrior.getId().toString(), potion.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Здоровье уже полное");
    }

    @Test
    void rejectsPotionForDefeatedCharacter() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        warrior.takeDamage(1000);
        GameItem potion = new GameItem("Potion", ItemKind.POTION, ItemRarity.COMMON, 40);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(potion.getId())).thenReturn(Optional.of(potion));

        assertThatThrownBy(() -> service.useItem(warrior.getId().toString(), potion.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("повержен");
    }

    @Test
    void rejectsUsingNonPotionAsPotion() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR);
        warrior.takeDamage(10);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        assertThatThrownBy(() -> service.useItem(warrior.getId().toString(), sword.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не зелье");
    }

    @Test
    void reportsMissingCharacterOnRead() {
        when(characters.findById(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getCharacter(warriorId()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Персонаж не найден");
    }

    @Test
    void rejectsUnknownItemFilterValues() {
        assertThatThrownBy(() -> service.listItems("AXE", null, null))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Неизвестный тип");
        assertThatThrownBy(() -> service.listItems(null, "SUPER_RARE", null))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Неизвестная редкость");
    }

    private static String warriorId() {
        return UUID.randomUUID().toString();
    }
}
