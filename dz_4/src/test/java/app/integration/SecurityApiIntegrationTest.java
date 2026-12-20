package app.integration;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверка HTTP API с учётными записями разных полномочий: аноним, обычный
 * пользователь, второй обычный пользователь и администратор. Запросы идут по
 * настоящему HTTP на случайный порт, то есть через весь Spring Security.
 */
class SecurityApiIntegrationTest extends DatabaseTest {

    private static final Pattern ID = Pattern.compile("\"id\":\"([0-9a-f-]{36})\"");

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Test
    void registrationAndBasicAuthentication() throws Exception {
        var register = call("POST", "/auth/register", null, null,
                "{\"username\":\"alice\",\"password\":\"password123\"}");
        assertThat(register.statusCode()).isEqualTo(201);
        assertThat(register.body())
                .contains("\"username\":\"alice\"")
                .contains("\"role\":\"USER\"")
                .contains("\"enabled\":true")
                .doesNotContain("password123")
                .doesNotContain("passwordHash");
        String aliceId = jsonId(register.body());
        assertThat(aliceId).isNotBlank();

        var duplicate = call("POST", "/auth/register", null, null,
                "{\"username\":\"ALICE\",\"password\":\"password123\"}");
        assertThat(duplicate.statusCode()).isEqualTo(409);
        assertThat(duplicate.body()).contains("\"error\":\"conflict\"");

        var shortPassword = call("POST", "/auth/register", null, null,
                "{\"username\":\"bob\",\"password\":\"short\"}");
        assertThat(shortPassword.statusCode()).isEqualTo(400);

        var badUsername = call("POST", "/auth/register", null, null,
                "{\"username\":\"bob smith\",\"password\":\"password123\"}");
        assertThat(badUsername.statusCode()).isEqualTo(400);

        var anonymous = call("GET", "/auth/me", null, null, null);
        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(anonymous.headers().firstValue("WWW-Authenticate"))
                .hasValueSatisfying(value -> assertThat(value).startsWith("Basic"));
        assertThat(anonymous.body()).contains("\"error\":\"unauthorized\"");

        var anonymousCharacters = call("GET", "/characters", null, null, null);
        assertThat(anonymousCharacters.statusCode()).isEqualTo(401);

        var wrongPassword = call("GET", "/auth/me", "alice", "wrong-password", null);
        assertThat(wrongPassword.statusCode()).isEqualTo(401);

        var me = call("GET", "/auth/me", "alice", "password123", null);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.body()).contains("\"username\":\"alice\"").contains("\"role\":\"USER\"");

        // Логин нечувствителен к регистру на входе, как и при регистрации.
        var meUpperCase = call("GET", "/auth/me", "ALICE", "password123", null);
        assertThat(meUpperCase.statusCode()).isEqualTo(200);
        assertThat(meUpperCase.body()).contains("\"username\":\"alice\"");

        var ping = call("GET", "/ping", null, null, null);
        assertThat(ping.statusCode()).isEqualTo(200);

        assertThat(userRepository.findById(java.util.UUID.fromString(aliceId))).isPresent();
    }

    @Test
    void userCannotReadOrModifyForeignResources() throws Exception {
        registerViaApi("alice");
        registerViaApi("bob");

        var aliceCharacter = call("POST", "/characters", "alice", PASSWORD,
                "{\"name\":\"Artur\",\"kind\":\"WARRIOR\"}");
        assertThat(aliceCharacter.statusCode()).isEqualTo(201);
        assertThat(aliceCharacter.body()).contains("\"ownerUsername\":\"alice\"");
        String aliceCharacterId = jsonId(aliceCharacter.body());

        var aliceItem = call("POST", "/items", "alice", PASSWORD,
                "{\"name\":\"Alice sword\",\"kind\":\"SWORD\",\"rarity\":\"COMMON\",\"power\":10}");
        assertThat(aliceItem.statusCode()).isEqualTo(201);
        assertThat(aliceItem.body())
                .contains("\"ownerUsername\":\"alice\"")
                .contains("\"ownerName\":null");
        String aliceItemId = jsonId(aliceItem.body());

        var equip = call("POST", "/characters/" + aliceCharacterId + "/equip", "alice", PASSWORD,
                "{\"itemId\":\"" + aliceItemId + "\"}");
        assertThat(equip.statusCode()).isEqualTo(200);

        var bobCharacter = call("POST", "/characters", "bob", PASSWORD,
                "{\"name\":\"Lancelot\",\"kind\":\"WARRIOR\"}");
        assertThat(bobCharacter.statusCode()).isEqualTo(201);
        String bobCharacterId = jsonId(bobCharacter.body());

        var bobItem = call("POST", "/items", "bob", PASSWORD,
                "{\"name\":\"Bob sword\",\"kind\":\"SWORD\",\"rarity\":\"COMMON\",\"power\":10}");
        assertThat(bobItem.statusCode()).isEqualTo(201);
        String bobItemId = jsonId(bobItem.body());

        // Чтение и изменение чужого персонажа.
        assertThat(call("GET", "/characters/" + aliceCharacterId, "bob", PASSWORD, null).statusCode())
                .isEqualTo(403);
        assertThat(call("PUT", "/characters/" + aliceCharacterId, "bob", PASSWORD,
                "{\"name\":\"Hacked\",\"kind\":\"MAGE\",\"level\":99}").statusCode())
                .isEqualTo(403);
        assertThat(call("DELETE", "/characters/" + aliceCharacterId, "bob", PASSWORD, null).statusCode())
                .isEqualTo(403);
        assertThat(call("POST", "/characters/" + aliceCharacterId + "/damage", "bob", PASSWORD,
                "{\"amount\":50}").statusCode())
                .isEqualTo(403);
        assertThat(call("POST", "/characters/" + aliceCharacterId + "/unequip", "bob", PASSWORD,
                "{\"slot\":\"weapon\"}").statusCode())
                .isEqualTo(403);
        assertThat(call("POST", "/characters/" + aliceCharacterId + "/equip", "bob", PASSWORD,
                "{\"itemId\":\"" + bobItemId + "\"}").statusCode())
                .isEqualTo(403);

        // Чтение и изменение чужого предмета.
        assertThat(call("GET", "/items/" + aliceItemId, "bob", PASSWORD, null).statusCode())
                .isEqualTo(403);
        assertThat(call("PUT", "/items/" + aliceItemId, "bob", PASSWORD,
                "{\"name\":\"Hacked\",\"kind\":\"SWORD\",\"rarity\":\"EPIC\",\"power\":999}").statusCode())
                .isEqualTo(403);
        assertThat(call("DELETE", "/items/" + aliceItemId, "bob", PASSWORD, null).statusCode())
                .isEqualTo(403);

        // Передача чужого предмета на своего персонажа.
        assertThat(call("POST", "/characters/" + aliceCharacterId + "/transfer-item", "bob", PASSWORD,
                "{\"itemId\":\"" + aliceItemId + "\",\"toCharacterId\":\"" + bobCharacterId + "\"}")
                .statusCode())
                .isEqualTo(403);

        // Списки не показывают чужие ресурсы.
        var bobCharacters = call("GET", "/characters", "bob", PASSWORD, null);
        assertThat(bobCharacters.statusCode()).isEqualTo(200);
        assertThat(bobCharacters.body()).contains(bobCharacterId).doesNotContain(aliceCharacterId);
        var bobItems = call("GET", "/items", "bob", PASSWORD, null);
        assertThat(bobItems.statusCode()).isEqualTo(200);
        assertThat(bobItems.body()).contains(bobItemId).doesNotContain(aliceItemId);

        // После всех отказов данные alice не изменились.
        var aliceCharacterAfter = call("GET", "/characters/" + aliceCharacterId, "alice", PASSWORD, null);
        assertThat(aliceCharacterAfter.statusCode()).isEqualTo(200);
        assertThat(aliceCharacterAfter.body())
                .contains("\"name\":\"Artur\"")
                .contains("\"kind\":\"WARRIOR\"")
                .contains("\"hp\":120")
                .contains("\"ownerUsername\":\"alice\"")
                .contains("\"WEAPON\":\"" + aliceItemId + "\"");
        var aliceItemAfter = call("GET", "/items/" + aliceItemId, "alice", PASSWORD, null);
        assertThat(aliceItemAfter.statusCode()).isEqualTo(200);
        assertThat(aliceItemAfter.body())
                .contains("\"name\":\"Alice sword\"")
                .contains("\"power\":10")
                .contains("\"equippedBy\":\"" + aliceCharacterId + "\"")
                .contains("\"ownerUsername\":\"alice\"");
        var bobItemAfter = call("GET", "/items/" + bobItemId, "bob", PASSWORD, null);
        assertThat(bobItemAfter.statusCode()).isEqualTo(200);
        assertThat(bobItemAfter.body()).contains("\"equippedBy\":null");
    }

    @Test
    void adminManagesUsersAndForeignResources() throws Exception {
        String carolId = registerViaApi("carol");
        var carolCharacter = call("POST", "/characters", "carol", PASSWORD,
                "{\"name\":\"Carol\",\"kind\":\"MAGE\"}");
        assertThat(carolCharacter.statusCode()).isEqualTo(201);
        String carolCharacterId = jsonId(carolCharacter.body());
        var carolItem = call("POST", "/items", "carol", PASSWORD,
                "{\"name\":\"Carol staff\",\"kind\":\"STAFF\",\"rarity\":\"EPIC\",\"power\":12}");
        assertThat(carolItem.statusCode()).isEqualTo(201);
        String carolItemId = jsonId(carolItem.body());

        var admin = createAdmin("root");
        String adminId = admin.getId().toString();

        // Обычный пользователь не может пользоваться админскими ручками.
        assertThat(call("GET", "/admin/users", "carol", PASSWORD, null).statusCode()).isEqualTo(403);
        assertThat(call("PATCH", "/admin/users/" + adminId, "carol", PASSWORD,
                "{\"role\":\"USER\",\"enabled\":false}").statusCode()).isEqualTo(403);
        assertThat(call("DELETE", "/admin/users/" + adminId, "carol", PASSWORD, null).statusCode())
                .isEqualTo(403);
        var adminAfterAttack = call("GET", "/admin/users/" + adminId, "root", PASSWORD, null);
        assertThat(adminAfterAttack.statusCode()).isEqualTo(200);
        assertThat(adminAfterAttack.body())
                .contains("\"role\":\"ADMIN\"")
                .contains("\"enabled\":true");

        var users = call("GET", "/admin/users", "root", PASSWORD, null);
        assertThat(users.statusCode()).isEqualTo(200);
        assertThat(users.body())
                .contains("\"username\":\"carol\"")
                .contains("\"username\":\"root\"");

        // Блокировка пользователя сразу запрещает вход.
        var disabled = call("PATCH", "/admin/users/" + carolId, "root", PASSWORD,
                "{\"enabled\":false}");
        assertThat(disabled.statusCode()).isEqualTo(200);
        assertThat(disabled.body()).contains("\"enabled\":false");
        assertThat(call("GET", "/auth/me", "carol", PASSWORD, null).statusCode()).isEqualTo(401);

        // Разблокировка возвращает доступ.
        assertThat(call("PATCH", "/admin/users/" + carolId, "root", PASSWORD,
                "{\"enabled\":true}").statusCode()).isEqualTo(200);
        assertThat(call("GET", "/auth/me", "carol", PASSWORD, null).statusCode()).isEqualTo(200);

        // Назначение администратором открывает админские ручки.
        var promoted = call("PATCH", "/admin/users/" + carolId, "root", PASSWORD,
                "{\"role\":\"ADMIN\"}");
        assertThat(promoted.statusCode()).isEqualTo(200);
        assertThat(promoted.body()).contains("\"role\":\"ADMIN\"");
        assertThat(call("GET", "/admin/users", "carol", PASSWORD, null).statusCode()).isEqualTo(200);

        // Пустое изменение отклоняется.
        assertThat(call("PATCH", "/admin/users/" + carolId, "root", PASSWORD, "{}").statusCode())
                .isEqualTo(400);

        // Администратор не может заблокировать/удалить сам себя.
        assertThat(call("PATCH", "/admin/users/" + adminId, "root", PASSWORD,
                "{\"enabled\":false}").statusCode()).isEqualTo(409);
        assertThat(call("DELETE", "/admin/users/" + adminId, "root", PASSWORD, null).statusCode())
                .isEqualTo(409);
        assertThat(call("GET", "/auth/me", "root", PASSWORD, null).statusCode()).isEqualTo(200);

        // Администратор видит и читает ресурсы других пользователей.
        var foreignCharacter = call("GET", "/characters/" + carolCharacterId, "root", PASSWORD, null);
        assertThat(foreignCharacter.statusCode()).isEqualTo(200);
        assertThat(foreignCharacter.body()).contains("\"ownerUsername\":\"carol\"");
        assertThat(call("GET", "/items/" + carolItemId, "root", PASSWORD, null).statusCode())
                .isEqualTo(200);
        var allCharacters = call("GET", "/characters", "root", PASSWORD, null);
        assertThat(allCharacters.statusCode()).isEqualTo(200);
        assertThat(allCharacters.body()).contains(carolCharacterId);

        // Удаление пользователя каскадом удаляет его ресурсы.
        assertThat(call("DELETE", "/admin/users/" + carolId, "root", PASSWORD, null).statusCode())
                .isEqualTo(204);
        assertThat(call("GET", "/admin/users/" + carolId, "root", PASSWORD, null).statusCode())
                .isEqualTo(404);
        assertThat(characterRepository.findById(java.util.UUID.fromString(carolCharacterId))).isEmpty();
        assertThat(itemRepository.findById(java.util.UUID.fromString(carolItemId))).isEmpty();
        assertThat(userRepository.findById(java.util.UUID.fromString(carolId))).isEmpty();
    }

    @Test
    void onlyAdminCanTransferItemToAnotherUsersCharacter() throws Exception {
        registerViaApi("alice");
        registerViaApi("bob");
        String aliceCharacterId = jsonId(call("POST", "/characters", "alice", PASSWORD,
                "{\"name\":\"Artur\",\"kind\":\"WARRIOR\"}").body());
        String bobCharacterId = jsonId(call("POST", "/characters", "bob", PASSWORD,
                "{\"name\":\"Lancelot\",\"kind\":\"WARRIOR\"}").body());
        String swordId = jsonId(call("POST", "/items", "alice", PASSWORD,
                "{\"name\":\"Sword\",\"kind\":\"SWORD\",\"rarity\":\"COMMON\",\"power\":10}").body());
        assertThat(call("POST", "/characters/" + aliceCharacterId + "/equip", "alice", PASSWORD,
                "{\"itemId\":\"" + swordId + "\"}").statusCode()).isEqualTo(200);

        var forbidden = call("POST", "/characters/" + aliceCharacterId + "/transfer-item", "alice", PASSWORD,
                "{\"itemId\":\"" + swordId + "\",\"toCharacterId\":\"" + bobCharacterId + "\"}");
        assertThat(forbidden.statusCode()).isEqualTo(403);
        assertThat(call("GET", "/items/" + swordId, "alice", PASSWORD, null).body())
                .contains("\"equippedBy\":\"" + aliceCharacterId + "\"")
                .contains("\"ownerUsername\":\"alice\"");

        createAdmin("root");
        var transferred = call("POST", "/characters/" + aliceCharacterId + "/transfer-item", "root", PASSWORD,
                "{\"itemId\":\"" + swordId + "\",\"toCharacterId\":\"" + bobCharacterId + "\"}");
        assertThat(transferred.statusCode()).isEqualTo(200);

        // Предмет перешёл получателю вместе с владением.
        assertThat(call("GET", "/items/" + swordId, "alice", PASSWORD, null).statusCode()).isEqualTo(403);
        var bobItem = call("GET", "/items/" + swordId, "bob", PASSWORD, null);
        assertThat(bobItem.statusCode()).isEqualTo(200);
        assertThat(bobItem.body())
                .contains("\"ownerUsername\":\"bob\"")
                .contains("\"equippedBy\":\"" + bobCharacterId + "\"");
        var aliceCharacter = call("GET", "/characters/" + aliceCharacterId, "alice", PASSWORD, null);
        assertThat(aliceCharacter.statusCode()).isEqualTo(200);
        assertThat(aliceCharacter.body()).doesNotContain(swordId);
        var bobCharacter = call("GET", "/characters/" + bobCharacterId, "bob", PASSWORD, null);
        assertThat(bobCharacter.statusCode()).isEqualTo(200);
        assertThat(bobCharacter.body()).contains(swordId);
    }

    private String registerViaApi(String username) throws Exception {
        var response = call("POST", "/auth/register", null, null,
                "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}");
        assertThat(response.statusCode()).isEqualTo(201);
        return jsonId(response.body());
    }

    private HttpRequest callBuilder(String method, String path, String username, String password,
                                    String body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(15))
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        if (username != null) {
            String credentials = username + ":" + password;
            builder.header("Authorization", "Basic " + Base64.getEncoder()
                    .encodeToString(credentials.getBytes(StandardCharsets.UTF_8)));
        }
        return builder.build();
    }

    private HttpResponse<String> call(String method, String path, String username, String password,
                                      String body) throws Exception {
        return http.send(callBuilder(method, path, username, password, body),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String jsonId(String body) {
        Matcher matcher = ID.matcher(body);
        assertThat(matcher.find()).as("id в ответе: %s", body).isTrue();
        return matcher.group(1);
    }
}
