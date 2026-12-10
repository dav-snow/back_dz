package app.service;

import app.domain.Character;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.Slot;
import app.repository.CharacterRepository;
import app.repository.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тесты предметных операций: экипировка, урон, зелья, смена класса.
 * Spring-контекст не поднимается.
 */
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

    // ------------------------------------------------------------------ экипировка

    @Test
    @DisplayName("Экипировка меняет состояние и персонажа, и предмета")
    void equipLinksBothSides() {
        GameItem sword = item("Меч", "SWORD", 10);

        Character result = service.equip(warrior.getId(), sword.getId());

        assertEquals(sword.getId(), result.getEquipped().get(Slot.WEAPON));
        assertEquals(warrior.getId(), sword.getEquippedBy());
    }

    @Test
    @DisplayName("Зелье нельзя экипировать")
    void equipRejectsPotion() {
        GameItem potion = item("Зелье", "POTION", 40);

        GameException e = assertThrows(GameException.class, () -> service.equip(warrior.getId(), potion.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNull(potion.getEquippedBy());
    }

    @Test
    @DisplayName("Класс не может использовать чужой предмет")
    void equipRejectsWrongClass() {
        GameItem staff = item("Посох", "STAFF", 12);
        GameItem plate = item("Латы", "PLATE", 8);

        assertEquals(GameException.Type.CONFLICT,
                assertThrows(GameException.class, () -> service.equip(warrior.getId(), staff.getId())).getType());
        assertEquals(GameException.Type.CONFLICT,
                assertThrows(GameException.class, () -> service.equip(mage.getId(), plate.getId())).getType());
    }

    @Test
    @DisplayName("Предмет нельзя надеть на второго персонажа")
    void equipRejectsAlreadyEquippedItem() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.equip(warrior.getId(), sword.getId());

        GameException e = assertThrows(GameException.class, () -> service.equip(mage.getId(), sword.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertEquals(warrior.getId(), sword.getEquippedBy());
    }

    @Test
    @DisplayName("Второй предмет в занятый слот не надевается")
    void equipRejectsBusySlot() {
        GameItem sword = item("Меч", "SWORD", 10);
        GameItem sword2 = item("Второй меч", "SWORD", 15);
        service.equip(warrior.getId(), sword.getId());

        GameException e = assertThrows(GameException.class, () -> service.equip(warrior.getId(), sword2.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNull(sword2.getEquippedBy());
    }

    @Test
    @DisplayName("Экипировка без itemId — ошибка 400")
    void equipRequiresItemId() {
        assertEquals(GameException.Type.BAD_REQUEST,
                assertThrows(GameException.class, () -> service.equip(warrior.getId(), "  ")).getType());
        assertEquals(GameException.Type.BAD_REQUEST,
                assertThrows(GameException.class, () -> service.equip(warrior.getId(), null)).getType());
    }

    @Test
    @DisplayName("Экипировка несуществующего предмета или персонажа — 404")
    void equipUnknownThrowsNotFound() {
        GameItem sword = item("Меч", "SWORD", 10);

        assertEquals(GameException.Type.NOT_FOUND,
                assertThrows(GameException.class, () -> service.equip(warrior.getId(), "нет-такого")).getType());
        assertEquals(GameException.Type.NOT_FOUND,
                assertThrows(GameException.class, () -> service.equip("нет-такого", sword.getId())).getType());
    }

    @Test
    @DisplayName("Снятие освобождает и персонажа, и предмет")
    void unequipFreesBothSides() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.equip(warrior.getId(), sword.getId());

        Character result = service.unequip(warrior.getId(), "weapon");

        assertTrue(result.getEquipped().isEmpty());
        assertNull(sword.getEquippedBy());
    }

    @Test
    @DisplayName("Снятие из пустого слота — конфликт")
    void unequipEmptySlotThrowsConflict() {
        GameException e = assertThrows(GameException.class, () -> service.unequip(warrior.getId(), "weapon"));

        assertEquals(GameException.Type.CONFLICT, e.getType());
    }

    @Test
    @DisplayName("Снятие с неизвестным слотом — ошибка 400")
    void unequipUnknownSlotThrowsBadRequest() {
        GameException e = assertThrows(GameException.class, () -> service.unequip(warrior.getId(), "head"));

        assertEquals(GameException.Type.BAD_REQUEST, e.getType());
    }

    // ------------------------------------------------------------------------ урон

    @Test
    @DisplayName("Урон уменьшает здоровье")
    void damageReducesHp() {
        Character result = service.damage(warrior.getId(), 50);

        assertEquals(70, result.getHp());
    }

    @Test
    @DisplayName("Здоровье не уходит в минус")
    void damageClampsHpAtZero() {
        service.damage(warrior.getId(), 1000);

        assertEquals(0, warrior.getHp());
    }

    @Test
    @DisplayName("Поверженному персонажу урон не наносится")
    void damageDeadCharacterThrowsConflict() {
        service.damage(warrior.getId(), 1000);

        GameException e = assertThrows(GameException.class, () -> service.damage(warrior.getId(), 10));

        assertEquals(GameException.Type.CONFLICT, e.getType());
    }

    @Test
    @DisplayName("Урон вне диапазона 1..1000 — ошибка 400")
    void damageValidatesAmount() {
        assertThrows(GameException.class, () -> service.damage(warrior.getId(), 0));
        assertThrows(GameException.class, () -> service.damage(warrior.getId(), 1001));
        assertThrows(GameException.class, () -> service.damage(warrior.getId(), null));
    }

    @Test
    @DisplayName("Урон несуществующему персонажу — 404")
    void damageUnknownCharacterThrowsNotFound() {
        GameException e = assertThrows(GameException.class, () -> service.damage("нет-такого", 10));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    // ---------------------------------------------------------------------- зелья

    @Test
    @DisplayName("Зелье лечит и расходуется")
    void potionHealsAndIsConsumed() {
        GameItem potion = item("Зелье", "POTION", 40);
        service.damage(warrior.getId(), 50);

        Character result = service.useItem(warrior.getId(), potion.getId());

        assertEquals(110, result.getHp());
        assertThrows(GameException.class, () -> service.getItem(potion.getId()));
        assertTrue(service.listItems(null, null, null).isEmpty());
    }

    @Test
    @DisplayName("Лечение не превышает максимум здоровья")
    void potionHealsUpToMax() {
        GameItem potion = item("Зелье", "POTION", 50);
        service.damage(warrior.getId(), 10);

        service.useItem(warrior.getId(), potion.getId());

        assertEquals(120, warrior.getHp());
    }

    @Test
    @DisplayName("При полном здоровье зелье не тратится")
    void potionAtFullHpThrowsConflictAndStays() {
        GameItem potion = item("Зелье", "POTION", 40);

        GameException e = assertThrows(GameException.class, () -> service.useItem(warrior.getId(), potion.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNotNull(service.getItem(potion.getId()));
    }

    @Test
    @DisplayName("Нельзя использовать не зелье")
    void useRejectsNonPotion() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.damage(warrior.getId(), 10);

        GameException e = assertThrows(GameException.class, () -> service.useItem(warrior.getId(), sword.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNotNull(service.getItem(sword.getId()));
    }

    @Test
    @DisplayName("Использование несуществующего предмета — 404")
    void useUnknownItemThrowsNotFound() {
        service.damage(warrior.getId(), 10);

        GameException e = assertThrows(GameException.class, () -> service.useItem(warrior.getId(), "нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    // ------------------------------------------------------- удаление и смена класса

    @Test
    @DisplayName("Удаление персонажа освобождает его предметы")
    void deleteCharacterFreesItems() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.equip(warrior.getId(), sword.getId());

        service.deleteCharacter(warrior.getId());

        assertNull(sword.getEquippedBy());
        assertEquals(1, service.listItems(null, null, true).size());
    }

    @Test
    @DisplayName("Класс с надетым чужим предметом сменить нельзя")
    void changeKindBlockedByEquippedItem() {
        GameItem staff = item("Посох", "STAFF", 12);
        service.equip(mage.getId(), staff.getId());

        GameException e = assertThrows(GameException.class,
                () -> service.updateCharacter(mage.getId(), "Мерлин", "WARRIOR"));

        assertEquals(GameException.Type.CONFLICT, e.getType());
    }

    @Test
    @DisplayName("После снятия предмета класс меняется")
    void changeKindAllowedAfterUnequip() {
        GameItem staff = item("Посох", "STAFF", 12);
        service.equip(mage.getId(), staff.getId());
        service.unequip(mage.getId(), "weapon");

        Character result = service.updateCharacter(mage.getId(), "Мерлин", "WARRIOR");

        assertEquals("WARRIOR", result.getKind().name());
        assertEquals(80, result.getHp());
    }

    @Test
    @DisplayName("Экипированный предмет нельзя удалить")
    void deleteEquippedItemThrowsConflict() {
        GameItem sword = item("Меч", "SWORD", 10);
        service.equip(warrior.getId(), sword.getId());

        GameException e = assertThrows(GameException.class, () -> service.deleteItem(sword.getId()));

        assertEquals(GameException.Type.CONFLICT, e.getType());
        assertNotNull(service.getItem(sword.getId()));
    }

    @Test
    @DisplayName("Фильтр free отражает состояние экипировки")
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
}
