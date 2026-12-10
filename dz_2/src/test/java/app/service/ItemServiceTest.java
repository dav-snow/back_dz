package app.service;

import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import app.repository.CharacterRepository;
import app.repository.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Тесты CRUD предметов, без Spring.
class ItemServiceTest {

    private GameService service;

    @BeforeEach
    void setUp() {
        service = new GameService(new CharacterRepository(), new ItemRepository());
    }

    @Test
    void createItemSetsFields() {
        GameItem item = service.createItem("Меч", "SWORD", "RARE", 10);

        assertNotNull(item.getId());
        assertEquals("Меч", item.getName());
        assertEquals(ItemKind.SWORD, item.getKind());
        assertEquals(ItemRarity.RARE, item.getRarity());
        assertEquals(10, item.getPower());
    }

    @Test
    void createDefaultsCommonRarity() {
        GameItem item = service.createItem("Меч", "SWORD", null, 5);

        assertEquals(ItemRarity.COMMON, item.getRarity());
    }

    @Test
    void createBadPowerRejected() {
        assertThrows(GameException.class, () -> service.createItem("Меч", "SWORD", "COMMON", null));
        assertThrows(GameException.class, () -> service.createItem("Меч", "SWORD", "COMMON", 0));
        assertThrows(GameException.class, () -> service.createItem("Меч", "SWORD", "COMMON", 1001));
    }

    @Test
    void createUnknownKindAndRarityRejected() {
        assertThrows(GameException.class, () -> service.createItem("Меч", "AXE", "COMMON", 10));
        assertThrows(GameException.class, () -> service.createItem("Меч", null, "COMMON", 10));
        assertThrows(GameException.class, () -> service.createItem("Меч", "SWORD", "LEGENDARY", 10));
    }

    @Test
    void createBlankNameRejected() {
        GameException e = assertThrows(GameException.class,
                () -> service.createItem("   ", "SWORD", "COMMON", 10));

        assertEquals(GameException.Type.BAD_REQUEST, e.getType());
    }

    @Test
    void getItemById() {
        GameItem item = service.createItem("Меч", "SWORD", "COMMON", 10);

        assertEquals(item, service.getItem(item.getId()));
    }

    @Test
    void getUnknownItemRejected() {
        GameException e = assertThrows(GameException.class, () -> service.getItem("нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    void listReturnsAll() {
        service.createItem("Меч", "SWORD", "COMMON", 10);
        service.createItem("Посох", "STAFF", "EPIC", 12);

        assertEquals(2, service.listItems(null, null, null).size());
    }

    @Test
    void listByKind() {
        service.createItem("Меч", "SWORD", "COMMON", 10);
        service.createItem("Посох", "STAFF", "EPIC", 12);
        service.createItem("Меч 2", "SWORD", "RARE", 15);

        List<GameItem> swords = service.listItems("sword", null, null);

        assertEquals(2, swords.size());
        for (GameItem item : swords) {
            assertEquals(ItemKind.SWORD, item.getKind());
        }
    }

    @Test
    void listByRarity() {
        service.createItem("Меч", "SWORD", "COMMON", 10);
        service.createItem("Посох", "STAFF", "EPIC", 12);

        List<GameItem> epic = service.listItems(null, "EPIC", null);

        assertEquals(1, epic.size());
        assertEquals(ItemRarity.EPIC, epic.get(0).getRarity());
    }

    @Test
    void listUnknownKindRejected() {
        assertThrows(GameException.class, () -> service.listItems("AXE", null, null));
        assertThrows(GameException.class, () -> service.listItems(null, "LEGENDARY", null));
    }

    @Test
    void updateItemFields() {
        GameItem item = service.createItem("Меч", "SWORD", "COMMON", 10);

        GameItem updated = service.updateItem(item.getId(), "Клинок", null, "EPIC", 14);

        assertEquals("Клинок", updated.getName());
        assertEquals(ItemRarity.EPIC, updated.getRarity());
        assertEquals(14, updated.getPower());
        assertEquals(ItemKind.SWORD, updated.getKind());
    }

    @Test
    void updateKindRejected() {
        GameItem item = service.createItem("Меч", "SWORD", "COMMON", 10);

        GameException e = assertThrows(GameException.class,
                () -> service.updateItem(item.getId(), "Меч", "STAFF", "COMMON", 10));

        assertEquals(GameException.Type.BAD_REQUEST, e.getType());
    }

    @Test
    void updateUnknownItemRejected() {
        GameException e = assertThrows(GameException.class,
                () -> service.updateItem("нет-такого", "Меч", "SWORD", "COMMON", 10));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    void deleteItem() {
        GameItem item = service.createItem("Меч", "SWORD", "COMMON", 10);

        service.deleteItem(item.getId());

        assertTrue(service.listItems(null, null, null).isEmpty());
    }

    @Test
    void deleteUnknownItemRejected() {
        GameException e = assertThrows(GameException.class, () -> service.deleteItem("нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }
}
