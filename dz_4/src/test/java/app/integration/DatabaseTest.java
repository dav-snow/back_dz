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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(DatabaseTest.SchemaCleanup.class)
abstract class DatabaseTest {

    protected static final String PASSWORD = "password123";
    private static final String SCHEMA = "dz4_test_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void isolateTestTables(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.hikari.schema", () -> SCHEMA);
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.flyway.schemas", () -> SCHEMA);
        properties.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
        properties.add("ADMIN_PASSWORD", () -> "");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SchemaCleanup {
        @Bean(destroyMethod = "close")
        AutoCloseable dropTestSchema(JdbcTemplate jdbc) {
            return () -> jdbc.execute("drop schema if exists " + SCHEMA + " cascade");
        }
    }

    @Autowired
    private JdbcTemplate jdbc;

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
        if (!SCHEMA.equals(jdbc.queryForObject("select current_schema()", String.class))) {
            throw new IllegalStateException("Отказ от очистки за пределами тестовой схемы");
        }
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
