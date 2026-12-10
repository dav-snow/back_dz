package app.service;

import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import app.repository.CharacterRepository;
import app.repository.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тесты CRUD предметов. Spring-контекст не поднимается.
 */
class ItemServiceTest {

    private GameService service;

    @BeforeEach
    void setUp() {
        service = new GameService(new CharacterRepository(), new ItemRepository());
    }

    @Test
    @DisplayName("Создание предмета: id, редкость и сила сохраняются")
    void createStoresItem() {
        GameItem item = service.createItem("Меч", "SWORD", "RARE", 10);

        assertNotNull(item.getId());
        assertEquals(ItemKind.SWORD, item.getKind());
        assertEquals(ItemRarity.RARE, item.getRarity());
        assertEquals(10, item.getPower());
    }

    @Test
    @DisplayName("Редкость по умолчанию — COMMON")
    void createDefaultsRarityToCommon() {
        GameItem item = service.createItem("Меч", "SWORD", null, 5);

        assertEquals(ItemRarity.COMMON, item.getRarity());
    }

    @Test
    @DisplayName("Создание предмета: неверная сила — ошибка")
    void createRejectsBadPower() {
        assertThrows(GameException.class, () -> service.createItem("Меч", "SWORD", "COMMON", null));
        assertThrows(GameException.class, () -> service.createItem("Меч", "SWORD", "COMMON", 0));
        assertThrows(GameException.class, () -> service.createItem("Меч", "SWORD", "COMMON", 1001));
    }

    @Test
    @DisplayName("Создание предмета: неверный тип или редкость — ошибка")
    void createRejectsUnknownKindAndRarity() {
        assertThrows(GameException.class, () -> service.createItem("Меч", "AXE", "COMMON", 10));
        assertThrows(GameException.class, () -> service.createItem("Меч", null, "COMMON", 10));
        assertThrows(GameException.class, () -> service.createItem("Меч", "SWORD", "LEGENDARY", 10));
    }

    @Test
    @DisplayName("Создание предмета: пустое имя — ошибка")
    void createRejectsBlankName() {
        GameException e = assertThrows(GameException.class,
                () -> service.createItem("   ", "SWORD", "COMMON", 10));

        assertEquals(GameException.Type.BAD_REQUEST, e.getType());
    }

    @Test
    @DisplayName("Получение предмета по id")
    void getReturnsItem() {
        GameItem item = service.createItem("Меч", "SWORD", "COMMON", 10);

        assertEquals(item, service.getItem(item.getId()));
    }

    @Test
    @DisplayName("Получение несуществующего предмета — ошибка 404")
    void getUnknownThrowsNotFound() {
        GameException e = assertThrows(GameException.class, () -> service.getItem("нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    @DisplayName("Список без фильтров возвращает все предметы")
    void listReturnsAll() {
        service.createItem("Меч", "SWORD", "COMMON", 10);
        service.createItem("Посох", "STAFF", "EPIC", 12);

        assertEquals(2, service.listItems(null, null, null).size());
    }

    @Test
    @DisplayName("Фильтрация по типу предмета")
    void listFiltersByKind() {
        service.createItem("Меч", "SWORD", "COMMON", 10);
        service.createItem("Посох", "STAFF", "EPIC", 12);
        service.createItem("Меч 2", "SWORD", "RARE", 15);

        List<GameItem> swords = service.listItems("sword", null, null);

        assertEquals(2, swords.size());
        assertTrue(swords.stream().allMatch(i -> i.getKind() == ItemKind.SWORD));
    }

    @Test
    @DisplayName("Фильтрация по редкости")
    void listFiltersByRarity() {
        service.createItem("Меч", "SWORD", "COMMON", 10);
        service.createItem("Посох", "STAFF", "EPIC", 12);

        List<GameItem> epic = service.listItems(null, "EPIC", null);

        assertEquals(1, epic.size());
        assertEquals(ItemRarity.EPIC, epic.get(0).getRarity());
    }

    @Test
    @DisplayName("Фильтр по неизвестному типу — ошибка")
    void listRejectsUnknownKind() {
        assertThrows(GameException.class, () -> service.listItems("AXE", null, null));
        assertThrows(GameException.class, () -> service.listItems(null, "LEGENDARY", null));
    }

    @Test
    @DisplayName("Изменение предмета: имя, редкость и сила")
    void updateChangesFields() {
        GameItem item = service.createItem("Меч", "SWORD", "COMMON", 10);

        GameItem updated = service.updateItem(item.getId(), "Клинок", null, "EPIC", 14);

        assertEquals("Клинок", updated.getName());
        assertEquals(ItemRarity.EPIC, updated.getRarity());
        assertEquals(14, updated.getPower());
    }

    @Test
    @DisplayName("Тип предмета менять нельзя")
    void updateRejectsKindChange() {
        GameItem item = service.createItem("Меч", "SWORD", "COMMON", 10);

        GameException e = assertThrows(GameException.class,
                () -> service.updateItem(item.getId(), "Меч", "STAFF", "COMMON", 10));

        assertEquals(GameException.Type.BAD_REQUEST, e.getType());
    }

    @Test
    @DisplayName("Изменение несуществующего предмета — ошибка 404")
    void updateUnknownThrowsNotFound() {
        GameException e = assertThrows(GameException.class,
                () -> service.updateItem("нет-такого", "Меч", "SWORD", "COMMON", 10));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    @DisplayName("Удаление предмета")
    void deleteRemovesItem() {
        GameItem item = service.createItem("Меч", "SWORD", "COMMON", 10);

        service.deleteItem(item.getId());

        assertTrue(service.listItems(null, null, null).isEmpty());
    }

    @Test
    @DisplayName("Удаление несуществующего предмета — ошибка 404")
    void deleteUnknownThrowsNotFound() {
        GameException e = assertThrows(GameException.class, () -> service.deleteItem("нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }
}
