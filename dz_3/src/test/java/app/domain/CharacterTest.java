package app.domain;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Поведение самой сущности, без сервиса, репозиториев и Spring.
class CharacterTest {

    private static GameItem sword() {
        return new GameItem("Меч", ItemKind.SWORD, ItemRarity.COMMON, 10);
    }

    @Test
    void newCharacterHasFullHpAndFirstLevel() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR);
        Character mage = new Character("Мерлин", CharacterKind.MAGE);

        assertEquals(120, warrior.getHp());
        assertEquals(120, warrior.getMaxHp());
        assertEquals(80, mage.getHp());
        assertEquals(80, mage.getMaxHp());
        assertEquals(1, warrior.getLevel());
    }

    @Test
    void takeDamageReducesHp() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR);

        warrior.takeDamage(30);

        assertEquals(90, warrior.getHp());
    }

    @Test
    void takeDamageDoesNotGoBelowZero() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR);

        warrior.takeDamage(500);

        assertEquals(0, warrior.getHp());
    }

    @Test
    void healRestoresHp() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR);
        warrior.takeDamage(50);

        warrior.heal(20);

        assertEquals(90, warrior.getHp());
    }

    @Test
    void healDoesNotExceedMaxHp() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR);
        warrior.takeDamage(10);

        warrior.heal(500);

        assertEquals(120, warrior.getHp());
    }

    @Test
    void setKindClampsHpToNewMax() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR);

        warrior.setKind(CharacterKind.MAGE);

        assertEquals(80, warrior.getHp());
        assertEquals(80, warrior.getMaxHp());
    }

    @Test
    void setKindKeepsHpWhenItFits() {
        Character mage = new Character("Мерлин", CharacterKind.MAGE);
        mage.takeDamage(50);

        mage.setKind(CharacterKind.WARRIOR);

        assertEquals(30, mage.getHp());
        assertEquals(120, mage.getMaxHp());
    }

    @Test
    void equippedInFindsItemBySlot() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR);
        GameItem sword = sword();
        sword.equipTo(warrior, Slot.WEAPON);
        warrior.getItems().add(sword);

        Optional<GameItem> found = warrior.equippedIn(Slot.WEAPON);

        assertTrue(found.isPresent());
        assertSame(sword, found.get());
        assertTrue(warrior.equippedIn(Slot.ARMOR).isEmpty());
    }

    @Test
    void unequippedItemIsFree() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR);
        GameItem sword = sword();
        sword.equipTo(warrior, Slot.WEAPON);

        assertFalse(sword.isFree());
        assertSame(warrior, sword.getOwner());

        sword.unequip();

        assertTrue(sword.isFree());
        assertEquals(null, sword.getEquippedSlot());
    }
}
