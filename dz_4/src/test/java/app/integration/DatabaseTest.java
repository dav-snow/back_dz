package app.integration;

import app.domain.AppUser;
import app.domain.Character;
import app.domain.GameItem;
import app.domain.Role;
import app.repository.AppUserRepository;
import app.repository.CharacterRepository;
import app.repository.GameItemRepository;
import app.service.AuthService;
import app.service.GameService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

/**
 * Общая база для интеграционных тестов: настоящий Spring-контекст, настоящий
 * PostgreSQL (база game_test) и поднятый веб-сервер на случайном порту.
 * Перед каждым тестом таблицы очищаются и создаётся пользователь currentUser,
 * от имени которого выполняются вспомогательные операции.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class DatabaseTest {

    protected static final String PASSWORD = "password123";

    @Autowired
    protected GameService service;

    @Autowired
    protected AuthService authService;

    @Autowired
    protected CharacterRepository characterRepository;

    @Autowired
    protected GameItemRepository itemRepository;

    @Autowired
    protected AppUserRepository userRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Value("${local.server.port}")
    protected int port;

    protected AppUser currentUser;

    @BeforeEach
    void cleanDatabase() {
        itemRepository.deleteAll();
        characterRepository.deleteAll();
        userRepository.deleteAll();
        currentUser = registerUser("user_" + UUID.randomUUID().toString().substring(0, 8));
        QueryCounter.reset();
    }

    protected AppUser registerUser(String username) {
        return authService.register(username, PASSWORD);
    }

    protected AppUser registerUser(String username, String password) {
        return authService.register(username, password);
    }

    protected AppUser createAdmin(String username) {
        return userRepository.save(new AppUser(username, passwordEncoder.encode(PASSWORD), Role.ADMIN));
    }

    protected Character createCharacter(String name, String kind) {
        return createCharacter(currentUser, name, kind);
    }

    protected Character createCharacter(AppUser owner, String name, String kind) {
        return service.createCharacter(owner, name, kind, null);
    }

    protected GameItem createItem(String name, String kind, String rarity, int power) {
        return createItem(currentUser, name, kind, rarity, power);
    }

    protected GameItem createItem(AppUser owner, String name, String kind, String rarity, int power) {
        return service.createItem(owner, name, kind, rarity, power);
    }

    protected Character equip(String characterId, String itemId) {
        return equip(currentUser, characterId, itemId);
    }

    protected Character equip(AppUser actor, String characterId, String itemId) {
        return service.equip(actor, characterId, itemId);
    }
}
