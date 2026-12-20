package app.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Поведение самой сущности, без сервиса и репозиториев.
class CharacterTest {

    @Test
    void newCharacterHasFullHp() {
        Character warrior = new Character("1", "Артур", CharacterKind.WARRIOR);
        Character mage = new Character("2", "Мерлин", CharacterKind.MAGE);

        assertEquals(120, warrior.getHp());
        assertEquals(120, warrior.getMaxHp());
        assertEquals(80, mage.getHp());
        assertEquals(80, mage.getMaxHp());
    }

    @Test
    void takeDamageReducesHp() {
        Character warrior = new Character("1", "Артур", CharacterKind.WARRIOR);

        warrior.takeDamage(30);

        assertEquals(90, warrior.getHp());
    }

    @Test
    void takeDamageDoesNotGoBelowZero() {
        Character warrior = new Character("1", "Артур", CharacterKind.WARRIOR);

        warrior.takeDamage(500);

        assertEquals(0, warrior.getHp());
    }

    @Test
    void healRestoresHp() {
        Character warrior = new Character("1", "Артур", CharacterKind.WARRIOR);
        warrior.takeDamage(50);

        warrior.heal(20);

        assertEquals(90, warrior.getHp());
    }

    @Test
    void healDoesNotExceedMaxHp() {
        Character warrior = new Character("1", "Артур", CharacterKind.WARRIOR);
        warrior.takeDamage(10);

        warrior.heal(500);

        assertEquals(120, warrior.getHp());
    }

    @Test
    void setKindClampsHpToNewMax() {
        Character warrior = new Character("1", "Артур", CharacterKind.WARRIOR);

        warrior.setKind(CharacterKind.MAGE);

        assertEquals(80, warrior.getHp());
        assertEquals(80, warrior.getMaxHp());
    }

    @Test
    void setKindKeepsHpWhenItFits() {
        Character mage = new Character("2", "Мерлин", CharacterKind.MAGE);
        mage.takeDamage(50);

        mage.setKind(CharacterKind.WARRIOR);

        assertEquals(30, mage.getHp());
        assertEquals(120, mage.getMaxHp());
    }

    @Test
    void equipAndUnequipSlot() {
        Character warrior = new Character("1", "Артур", CharacterKind.WARRIOR);

        warrior.equip(Slot.WEAPON, "item-1");

        assertEquals("item-1", warrior.getEquipped().get(Slot.WEAPON));
        assertEquals("item-1", warrior.unequip(Slot.WEAPON));
        assertTrue(warrior.getEquipped().isEmpty());
        assertNull(warrior.unequip(Slot.ARMOR));
    }

    @Test
    void equipOtherSlotDoesNotReplaceExisting() {
        Character warrior = new Character("1", "Артур", CharacterKind.WARRIOR);
        warrior.equip(Slot.WEAPON, "sword");

        warrior.equip(Slot.ARMOR, "plate");

        assertEquals("sword", warrior.getEquipped().get(Slot.WEAPON));
        assertEquals("plate", warrior.getEquipped().get(Slot.ARMOR));
        assertEquals(2, warrior.getEquipped().size());
    }
}
