package app.service;

import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.repository.CharacterRepository;
import app.repository.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Тесты CRUD персонажей. Spring не поднимаем, сервис создаём руками.
class CharacterServiceTest {

    private GameService service;

    @BeforeEach
    void setUp() {
        service = new GameService(new CharacterRepository(), new ItemRepository());
    }

    @Test
    void createCharacterSetsFields() {
        Character warrior = service.createCharacter("Артур", "WARRIOR");
        Character mage = service.createCharacter("Мерлин", "MAGE");

        assertNotNull(warrior.getId());
        assertEquals("Артур", warrior.getName());
        assertEquals(CharacterKind.WARRIOR, warrior.getKind());
        assertEquals(120, warrior.getHp());
        assertEquals(80, mage.getHp());
        assertFalse(warrior.getId().equals(mage.getId()));
    }

    @Test
    void createTrimsNameAndAcceptsLowerCaseKind() {
        Character character = service.createCharacter("  Артур  ", "wArRiOr");

        assertEquals("Артур", character.getName());
        assertEquals(CharacterKind.WARRIOR, character.getKind());
    }

    @Test
    void createBlankNameRejected() {
        assertEquals(GameException.Type.BAD_REQUEST,
                assertThrows(GameException.class, () -> service.createCharacter("   ", "MAGE")).getType());
        assertEquals(GameException.Type.BAD_REQUEST,
                assertThrows(GameException.class, () -> service.createCharacter(null, "MAGE")).getType());
    }

    @Test
    void createTooLongNameRejected() {
        String longName = "я".repeat(65);

        GameException e = assertThrows(GameException.class, () -> service.createCharacter(longName, "MAGE"));

        assertEquals(GameException.Type.BAD_REQUEST, e.getType());
    }

    @Test
    void createUnknownKindRejected() {
        assertThrows(GameException.class, () -> service.createCharacter("Робот", "ROBOT"));
        assertThrows(GameException.class, () -> service.createCharacter("Без класса", null));
    }

    @Test
    void getCharacterById() {
        Character created = service.createCharacter("Артур", "WARRIOR");

        assertEquals(created, service.getCharacter(created.getId()));
    }

    @Test
    void getUnknownCharacterRejected() {
        GameException e = assertThrows(GameException.class, () -> service.getCharacter("нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    void listReturnsAll() {
        service.createCharacter("Артур", "WARRIOR");
        service.createCharacter("Мерлин", "MAGE");

        assertEquals(2, service.listCharacters(null).size());
    }

    @Test
    void listByKind() {
        service.createCharacter("Артур", "WARRIOR");
        service.createCharacter("Мерлин", "MAGE");

        List<Character> mages = service.listCharacters("mage");

        assertEquals(1, mages.size());
        assertEquals(CharacterKind.MAGE, mages.get(0).getKind());
        assertEquals(2, service.listCharacters("").size());
    }

    @Test
    void listUnknownKindRejected() {
        assertThrows(GameException.class, () -> service.listCharacters("ROBOT"));
    }

    @Test
    void updateNameAndKind() {
        Character character = service.createCharacter("Артур", "WARRIOR");

        Character updated = service.updateCharacter(character.getId(), "Мерлин", "MAGE");

        assertEquals("Мерлин", updated.getName());
        assertEquals(CharacterKind.MAGE, updated.getKind());
    }

    @Test
    void updateKindClampsHp() {
        Character character = service.createCharacter("Артур", "WARRIOR");

        service.updateCharacter(character.getId(), "Артур", "MAGE");

        assertEquals(80, character.getHp());
        assertEquals(80, character.getMaxHp());
    }

    @Test
    void updateSameKindKeepsHp() {
        Character character = service.createCharacter("Артур", "WARRIOR");

        service.updateCharacter(character.getId(), "Артур Великий", "WARRIOR");

        assertEquals(120, character.getHp());
        assertEquals("Артур Великий", character.getName());
    }

    @Test
    void updateUnknownCharacterRejected() {
        GameException e = assertThrows(GameException.class,
                () -> service.updateCharacter("нет-такого", "Имя", "MAGE"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    void updateValidatesFields() {
        Character character = service.createCharacter("Артур", "WARRIOR");

        assertThrows(GameException.class, () -> service.updateCharacter(character.getId(), "  ", "WARRIOR"));
        assertThrows(GameException.class, () -> service.updateCharacter(character.getId(), "Артур", "ROBOT"));
    }

    @Test
    void deleteCharacter() {
        Character character = service.createCharacter("Артур", "WARRIOR");

        service.deleteCharacter(character.getId());

        assertTrue(service.listCharacters(null).isEmpty());
    }

    @Test
    void deleteUnknownCharacterRejected() {
        GameException e = assertThrows(GameException.class, () -> service.deleteCharacter("нет-такого"));

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }
}
