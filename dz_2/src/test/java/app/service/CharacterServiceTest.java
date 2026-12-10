package app.service;

import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.repository.CharacterRepository;
import app.repository.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тесты персонажей. Spring-контекст не поднимается: сервис создаётся вручную.
 */
class CharacterServiceTest {

    private GameService service;

    @BeforeEach
    void setUp() {
        service = new GameService(new CharacterRepository(), new ItemRepository());
    }

    @Test
    @DisplayName("Создание персонажа: выдаётся id и здоровье по классу")
    void createAssignsIdAndHp() {
        Character warrior = service.createCharacter("Артур", "WARRIOR");
        Character mage = service.createCharacter("Мерлин", "MAGE");

        assertNotNull(warrior.getId());
        assertEquals(120, warrior.getHp());
        assertEquals(80, mage.getHp());
        assertFalse(warrior.getId().equals(mage.getId()));
    }

    @Test
    @DisplayName("Создание персонажа: имя обрезается по краям, регистр класса не важен")
    void createTrimsNameAndAcceptsLowerCaseKind() {
        Character character = service.createCharacter("  Артур  ", "wArRiOr");

        assertEquals("Артур", character.getName());
        assertEquals(CharacterKind.WARRIOR, character.getKind());
    }

    @Test
    @DisplayName("Создание персонажа: пустое имя — ошибка 400")
    void createRejectsBlankName() {
        assertEquals(GameException.Type.BAD_REQUEST,
                assertThrows(GameException.class, () -> service.createCharacter("   ", "MAGE")).getType());
        assertEquals(GameException.Type.BAD_REQUEST,
                assertThrows(GameException.class, () -> service.createCharacter(null, "MAGE")).getType());
    }

    @Test
    @DisplayName("Создание персонажа: имя длиннее 64 символов — ошибка")
    void createRejectsTooLongName() {
        String longName = "я".repeat(65);

        GameException e = assertThrows(GameException.class, () -> service.createCharacter(longName, "MAGE"));
        assertEquals(GameException.Type.BAD_REQUEST, e.getType());
    }

    @Test
    @DisplayName("Создание персонажа: неизвестный класс — ошибка")
    void createRejectsUnknownKind() {
        assertThrows(GameException.class, () -> service.createCharacter("Робот", "ROBOT"));
        assertThrows(GameException.class, () -> service.createCharacter("Без класса", null));
    }

    @Test
    @DisplayName("Получение персонажа по id")
    void getReturnsCharacter() {
        Character created = service.createCharacter("Артур", "WARRIOR");

        assertEquals(created, service.getCharacter(created.getId()));
    }

    @Test
    @DisplayName("Получение несуществующего персонажа — ошибка 404")
    void getUnknownThrowsNotFound() {
        GameException e = assertThrows(GameException.class, () -> service.getCharacter("нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    @DisplayName("Список без фильтра возвращает всех")
    void listReturnsAll() {
        service.createCharacter("Артур", "WARRIOR");
        service.createCharacter("Мерлин", "MAGE");

        assertEquals(2, service.listCharacters(null).size());
    }

    @Test
    @DisplayName("Фильтр по классу и пустой фильтр")
    void listFiltersByKind() {
        service.createCharacter("Артур", "WARRIOR");
        service.createCharacter("Мерлин", "MAGE");

        List<Character> mages = service.listCharacters("mage");
        assertEquals(1, mages.size());
        assertEquals(CharacterKind.MAGE, mages.get(0).getKind());

        assertEquals(2, service.listCharacters("").size());
    }

    @Test
    @DisplayName("Фильтр по неизвестному классу — ошибка")
    void listRejectsUnknownKind() {
        assertThrows(GameException.class, () -> service.listCharacters("ROBOT"));
    }

    @Test
    @DisplayName("Изменение персонажа: имя и класс")
    void updateChangesFields() {
        Character character = service.createCharacter("Артур", "WARRIOR");

        Character updated = service.updateCharacter(character.getId(), "Мерлин", "MAGE");

        assertEquals("Мерлин", updated.getName());
        assertEquals(CharacterKind.MAGE, updated.getKind());
    }

    @Test
    @DisplayName("Смена класса понижает здоровье до нового максимума")
    void updateKindClampsHp() {
        Character character = service.createCharacter("Артур", "WARRIOR");
        assertEquals(120, character.getHp());

        service.updateCharacter(character.getId(), "Артур", "MAGE");

        assertEquals(80, character.getHp());
        assertEquals(80, character.getMaxHp());
    }

    @Test
    @DisplayName("Смена класса на тот же не трогает здоровье")
    void updateSameKindKeepsHp() {
        Character character = service.createCharacter("Артур", "WARRIOR");

        service.updateCharacter(character.getId(), "Артур Великий", "WARRIOR");

        assertEquals(120, character.getHp());
        assertEquals("Артур Великий", character.getName());
    }

    @Test
    @DisplayName("Изменение несуществующего персонажа — ошибка 404")
    void updateUnknownThrowsNotFound() {
        GameException e = assertThrows(GameException.class,
                () -> service.updateCharacter("нет-такого", "Имя", "MAGE"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    @DisplayName("Изменение с некорректными данными — ошибка 400")
    void updateValidatesFields() {
        Character character = service.createCharacter("Артур", "WARRIOR");

        assertThrows(GameException.class, () -> service.updateCharacter(character.getId(), "  ", "WARRIOR"));
        assertThrows(GameException.class, () -> service.updateCharacter(character.getId(), "Артур", "ROBOT"));
    }

    @Test
    @DisplayName("Удаление персонажа")
    void deleteRemovesCharacter() {
        Character character = service.createCharacter("Артур", "WARRIOR");

        service.deleteCharacter(character.getId());

        assertTrue(service.listCharacters(null).isEmpty());
    }

    @Test
    @DisplayName("Удаление несуществующего персонажа — ошибка 404")
    void deleteUnknownThrowsNotFound() {
        GameException e = assertThrows(GameException.class, () -> service.deleteCharacter("нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }
}
