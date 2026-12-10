package app.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Связи между перечислениями: какой слот у предмета и кто что может носить.
class ItemRulesTest {

    @Test
    void weaponsUseWeaponSlot() {
        assertEquals(Slot.WEAPON, ItemKind.SWORD.getSlot());
        assertEquals(Slot.WEAPON, ItemKind.STAFF.getSlot());
    }

    @Test
    void armorUsesArmorSlot() {
        assertEquals(Slot.ARMOR, ItemKind.PLATE.getSlot());
        assertEquals(Slot.ARMOR, ItemKind.ROBE.getSlot());
    }

    @Test
    void potionHasNoSlot() {
        assertNull(ItemKind.POTION.getSlot());
    }

    @Test
    void warriorCanUseSwordAndPlate() {
        CharacterKind warrior = CharacterKind.WARRIOR;

        assertTrue(warrior.canUse(ItemKind.SWORD));
        assertTrue(warrior.canUse(ItemKind.PLATE));
        assertFalse(warrior.canUse(ItemKind.STAFF));
        assertFalse(warrior.canUse(ItemKind.ROBE));
        assertFalse(warrior.canUse(ItemKind.POTION));
    }

    @Test
    void mageCanUseStaffAndRobe() {
        CharacterKind mage = CharacterKind.MAGE;

        assertTrue(mage.canUse(ItemKind.STAFF));
        assertTrue(mage.canUse(ItemKind.ROBE));
        assertFalse(mage.canUse(ItemKind.SWORD));
        assertFalse(mage.canUse(ItemKind.PLATE));
        assertFalse(mage.canUse(ItemKind.POTION));
    }

    @Test
    void slotByNameAcceptsWireAndEnumNames() {
        assertEquals(Slot.WEAPON, Slot.byName("weapon"));
        assertEquals(Slot.WEAPON, Slot.byName("WEAPON"));
        assertEquals(Slot.ARMOR, Slot.byName("Armor"));
        assertNull(Slot.byName("head"));
        assertNull(Slot.byName(null));
    }

    @Test
    void slotHasWireName() {
        assertEquals("weapon", Slot.WEAPON.getWireName());
        assertEquals("armor", Slot.ARMOR.getWireName());
    }
}
