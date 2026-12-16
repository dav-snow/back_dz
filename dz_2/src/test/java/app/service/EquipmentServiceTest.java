package app.service;

import app.domain.Character;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.Slot;
import app.repository.CharacterRepository;
import app.repository.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Экипировка, урон, зелья и смена класса. Spring не поднимаем.
class EquipmentServiceTest {

    private GameService service;
    private Character warrior;
    private Character mage;

    @BeforeEach
    void setUp() {
        service = new GameService(new CharacterRepository(), new ItemRepository());
        warrior = service.createCharacter("Артур", "WARRIOR");
        mage = service.createCharacter("Мерлин", "MAGE");
    }

    private GameItem item(String name, String kind, int power) {
        return service.createItem(name, kind, "COMMON", power);
    }

    @Test
    void equipSetsBothSides() {
        GameItem sword = item("Меч", "SWORD", 10);

        Character result = service.equip(warrior.getId(), sword.getId());

        assertEquals(sword.getId(), result.getEquipped().get(Slot.WEAPON));
        assertEquals(warrior.getId(), sword.getEquippedBy());
    }

    @Test
    void equipPotionRejected() {
        GameItem potion = item("Зелье", "POTION", 40);

        GameException e = assertThrows(GameException.class, () -> service.equip(warrior.getId(), potion.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNull(potion.getEquippedBy());
    }

    @Test
    void equipWrongClassRejected() {
        GameItem staff = item("Посох", "STAFF", 12);
        GameItem plate = item("Латы", "PLATE", 8);

        assertEquals(GameException.Type.CONFLICT,
                assertThrows(GameException.class, () -> service.equip(warrior.getId(), staff.getId())).getType());
        assertEquals(GameException.Type.CONFLICT,
                assertThrows(GameException.class, () -> service.equip(mage.getId(), plate.getId())).getType());
    }

    @Test
    void equipAlreadyEquippedRejected() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.equip(warrior.getId(), sword.getId());

        GameException e = assertThrows(GameException.class, () -> service.equip(mage.getId(), sword.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertEquals(warrior.getId(), sword.getEquippedBy());
    }

    @Test
    void equipBusySlotRejected() {
        GameItem sword = item("Меч", "SWORD", 10);
        GameItem sword2 = item("Второй меч", "SWORD", 15);
        service.equip(warrior.getId(), sword.getId());

        GameException e = assertThrows(GameException.class, () -> service.equip(warrior.getId(), sword2.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNull(sword2.getEquippedBy());
    }

    @Test
    void equipWithoutItemIdRejected() {
        assertEquals(GameException.Type.BAD_REQUEST,
                assertThrows(GameException.class, () -> service.equip(warrior.getId(), "  ")).getType());
        assertEquals(GameException.Type.BAD_REQUEST,
                assertThrows(GameException.class, () -> service.equip(warrior.getId(), null)).getType());
    }

    @Test
    void equipUnknownIdsRejected() {
        GameItem sword = item("Меч", "SWORD", 10);

        assertEquals(GameException.Type.NOT_FOUND,
                assertThrows(GameException.class, () -> service.equip(warrior.getId(), "нет-такого")).getType());
        assertEquals(GameException.Type.NOT_FOUND,
                assertThrows(GameException.class, () -> service.equip("нет-такого", sword.getId())).getType());
    }

    @Test
    void unequipFreesBothSides() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.equip(warrior.getId(), sword.getId());

        Character result = service.unequip(warrior.getId(), "weapon");

        assertTrue(result.getEquipped().isEmpty());
        assertNull(sword.getEquippedBy());
    }

    @Test
    void unequipEmptySlotRejected() {
        GameException e = assertThrows(GameException.class, () -> service.unequip(warrior.getId(), "weapon"));

        assertEquals(GameException.Type.CONFLICT, e.getType());
    }

    @Test
    void unequipUnknownSlotRejected() {
        GameException e = assertThrows(GameException.class, () -> service.unequip(warrior.getId(), "head"));

        assertEquals(GameException.Type.BAD_REQUEST, e.getType());
    }

    @Test
    void damageReducesHp() {
        Character result = service.damage(warrior.getId(), 50);

        assertEquals(70, result.getHp());
    }

    @Test
    void damageClampsHpAtZero() {
        service.damage(warrior.getId(), 1000);

        assertEquals(0, warrior.getHp());
    }

    @Test
    void damageDeadCharacterRejected() {
        service.damage(warrior.getId(), 1000);

        GameException e = assertThrows(GameException.class, () -> service.damage(warrior.getId(), 10));

        assertEquals(GameException.Type.CONFLICT, e.getType());
    }

    @Test
    void damageBadAmountRejected() {
        assertThrows(GameException.class, () -> service.damage(warrior.getId(), 0));
        assertThrows(GameException.class, () -> service.damage(warrior.getId(), 1001));
        assertThrows(GameException.class, () -> service.damage(warrior.getId(), null));
    }

    @Test
    void damageUnknownCharacterRejected() {
        GameException e = assertThrows(GameException.class, () -> service.damage("нет-такого", 10));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    void potionHealsAndConsumed() {
        GameItem potion = item("Зелье", "POTION", 40);
        service.damage(warrior.getId(), 50);

        Character result = service.useItem(warrior.getId(), potion.getId());

        assertEquals(110, result.getHp());
        assertThrows(GameException.class, () -> service.getItem(potion.getId()));
        assertTrue(service.listItems(null, null, null).isEmpty());
    }

    @Test
    void potionHealsToMaxHp() {
        GameItem potion = item("Зелье", "POTION", 50);
        service.damage(warrior.getId(), 10);

        service.useItem(warrior.getId(), potion.getId());

        assertEquals(120, warrior.getHp());
    }

    @Test
    void potionAtFullHpRejected() {
        GameItem potion = item("Зелье", "POTION", 40);

        GameException e = assertThrows(GameException.class, () -> service.useItem(warrior.getId(), potion.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNotNull(service.getItem(potion.getId()));
    }

    @Test
    void useNonPotionRejected() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.damage(warrior.getId(), 10);

        GameException e = assertThrows(GameException.class, () -> service.useItem(warrior.getId(), sword.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNotNull(service.getItem(sword.getId()));
    }

    @Test
    void useUnknownItemRejected() {
        service.damage(warrior.getId(), 10);

        GameException e = assertThrows(GameException.class, () -> service.useItem(warrior.getId(), "нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    void deleteCharacterFreesItems() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.equip(warrior.getId(), sword.getId());

        service.deleteCharacter(warrior.getId());

        assertNull(sword.getEquippedBy());
        assertEquals(1, service.listItems(null, null, true).size());
    }

    @Test
    void changeKindWithWrongItemRejected() {
        GameItem staff = item("Посох", "STAFF", 12);
        service.equip(mage.getId(), staff.getId());

        GameException e = assertThrows(GameException.class,
                () -> service.updateCharacter(mage.getId(), "Мерлин", "WARRIOR"));

        assertEquals(GameException.Type.CONFLICT, e.getType());
    }

    @Test
    void changeKindAfterUnequipAllowed() {
        GameItem staff = item("Посох", "STAFF", 12);
        service.equip(mage.getId(), staff.getId());
        service.unequip(mage.getId(), "weapon");

        Character result = service.updateCharacter(mage.getId(), "Мерлин", "WARRIOR");

        assertEquals("WARRIOR", result.getKind().name());
        assertEquals(80, result.getHp());
        assertEquals(120, result.getMaxHp());
    }

    @Test
    void deleteEquippedItemRejected() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.equip(warrior.getId(), sword.getId());

        GameException e = assertThrows(GameException.class, () -> service.deleteItem(sword.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNotNull(service.getItem(sword.getId()));
    }

    @Test
    void freeFilterReflectsEquipment() {
        GameItem sword = item("Меч", "SWORD", 10);
        GameItem staff = item("Посох", "STAFF", 12);
        service.equip(warrior.getId(), sword.getId());

        List<GameItem> free = service.listItems(null, null, true);
        List<GameItem> busy = service.listItems(null, null, false);

        assertEquals(1, free.size());
        assertEquals(staff.getId(), free.get(0).getId());
        assertEquals(1, busy.size());
        assertEquals(sword.getId(), busy.get(0).getId());
    }

    @Test
    void mageEquipsStaffAndRobe() {
        GameItem staff = item("Посох", "STAFF", 12);
        GameItem robe = item("Мантия", "ROBE", 5);

        service.equip(mage.getId(), staff.getId());
        service.equip(mage.getId(), robe.getId());

        assertEquals(2, mage.getEquipped().size());
        assertEquals(mage.getId(), staff.getEquippedBy());
        assertEquals(mage.getId(), robe.getEquippedBy());
    }

    @Test
    void filtersCanBeCombined() {
        GameItem commonSword = item("Меч", "SWORD", 10);
        GameItem rareSword = service.createItem("Меч 2", "SWORD", "RARE", 15);
        GameItem rareStaff = service.createItem("Посох", "STAFF", "RARE", 12);

        List<GameItem> rareSwords = service.listItems("SWORD", "RARE", null);

        assertEquals(1, rareSwords.size());
        assertEquals(rareSword.getId(), rareSwords.get(0).getId());
        assertEquals(2, service.listItems(null, "RARE", null).size());
        assertEquals(0, service.listItems("POTION", null, null).size());
        assertEquals(3, service.listItems(null, null, null).size());
        assertEquals(rareStaff.getId(), service.listItems("STAFF", "RARE", null).get(0).getId());
        assertEquals(commonSword.getId(), service.listItems("SWORD", "COMMON", true).get(0).getId());
    }

    @Test
    void potionForDeadCharacterRejected() {
        GameItem potion = item("Зелье", "POTION", 40);
        service.damage(warrior.getId(), 1000);

        GameException e = assertThrows(GameException.class, () -> service.useItem(warrior.getId(), potion.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertEquals(0, warrior.getHp());
        assertNotNull(service.getItem(potion.getId()));
    }
}
