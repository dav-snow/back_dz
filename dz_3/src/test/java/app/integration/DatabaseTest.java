package app.integration;

import app.repository.CharacterRepository;
import app.repository.GameItemRepository;
import app.service.GameService;
import app.web.dto.CharacterResponse;
import app.web.dto.ItemResponse;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Общая база для интеграционных тестов: настоящий Spring-контекст и настоящий
 * PostgreSQL (база game_test). Перед каждым тестом таблицы очищаются.
 */
@SpringBootTest
abstract class DatabaseTest {

    @Autowired
    protected GameService service;

    @Autowired
    protected CharacterRepository characterRepository;

    @Autowired
    protected GameItemRepository itemRepository;

    @BeforeEach
    void cleanDatabase() {
        itemRepository.deleteAll();
        characterRepository.deleteAll();
        QueryCounter.reset();
    }

    protected CharacterResponse createCharacter(String name, String kind) {
        return service.createCharacter(name, kind);
    }

    protected ItemResponse createItem(String name, String kind, String rarity, int power) {
        return service.createItem(name, kind, rarity, power);
    }

    protected CharacterResponse equip(String characterId, String itemId) {
        return service.equip(characterId, itemId);
    }
}
