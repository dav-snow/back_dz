package app.integration;

import app.domain.AppUser;
import app.domain.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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

        assertThat(userRepository.findById(UUID.fromString(aliceId))).isPresent();
    }

    @Test
    void simultaneousRegistrationWithDifferentCaseHasOneWinner() throws Exception {
        var first = callBuilder("POST", "/auth/register", null, null,
                "{\"username\":\"racer\",\"password\":\"first-password\"}");
        var second = callBuilder("POST", "/auth/register", null, null,
                "{\"username\":\"RACER\",\"password\":\"second-password\"}");
        var firstResponse = http.sendAsync(first, HttpResponse.BodyHandlers.ofString());
        var secondResponse = http.sendAsync(second, HttpResponse.BodyHandlers.ofString());
        int firstStatus = firstResponse.join().statusCode();
        int secondStatus = secondResponse.join().statusCode();

        assertThat(new int[]{firstStatus, secondStatus}).containsExactlyInAnyOrder(201, 409);
        assertThat(userRepository.findAll()).filteredOn(u -> u.getUsername().equalsIgnoreCase("racer")).hasSize(1);
        String winner = firstStatus == 201 ? "first-password" : "second-password";
        String other = firstStatus == 201 ? "second-password" : "first-password";
        assertThat(call("GET", "/auth/me", "Racer", winner, null).statusCode()).isEqualTo(200);
        assertThat(call("GET", "/auth/me", "Racer", other, null).statusCode()).isEqualTo(401);
    }

    @Test
    void registrationCannotAssignAdministrativeRights() throws Exception {
        var response = call("POST", "/auth/register", null, null,
                "{\"username\":\"bob\",\"password\":\"password123\",\"role\":\"ADMIN\",\"enabled\":false}");

        assertThat(response.statusCode()).isEqualTo(201);
        var stored = userRepository.findByUsernameIgnoreCase("bob").orElseThrow();
        assertThat(stored.getRole()).isEqualTo(Role.USER);
        assertThat(stored.isEnabled()).isTrue();
        assertThat(call("GET", "/admin/users", "bob", PASSWORD, null).statusCode()).isEqualTo(403);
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
        assertThat(characterRepository.findById(UUID.fromString(carolCharacterId))).isEmpty();
        assertThat(itemRepository.findById(UUID.fromString(carolItemId))).isEmpty();
        assertThat(userRepository.findById(UUID.fromString(carolId))).isEmpty();
    }

    @Test
    void jsonBodyLimitAppliesWithAndWithoutContentLength() throws Exception {
        String path = "/auth/register";
        String json = "{\"username\":\"large\",\"password\":\"password123\"}";
        String boundary = json + " ".repeat(1_000_000 - json.length());
        var knownLength = callBuilder("POST", path, null, null, boundary + " ");
        var streamed = HttpRequest.newBuilder(knownLength, (name, value) -> true)
                .version(HttpClient.Version.HTTP_1_1)
                .POST(HttpRequest.BodyPublishers.ofInputStream(
                        () -> new ByteArrayInputStream((boundary + " ").getBytes(StandardCharsets.UTF_8))))
                .build();

        assertThat(http.send(knownLength, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(413);
        assertThat(http.send(streamed, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(413);
        assertThat(userRepository.existsByUsernameIgnoreCase("large")).isFalse();
        assertThat(call("POST", path, null, null, boundary).statusCode()).isEqualTo(201);
    }

    @Test
    void unsupportedResponseFormatCannotRegisterUserOrChangeRole() throws Exception {
        createAdmin("root");
        var register = callBuilder("POST", "/auth/register", null, null,
                "{\"username\":\"newuser\",\"password\":\"password123\"}");
        var promote = callBuilder("PATCH", "/admin/users/" + currentUser.getId(), "root", PASSWORD,
                "{\"role\":\"ADMIN\"}");

        assertThat(requestXml(register)).isEqualTo(406);
        assertThat(userRepository.existsByUsernameIgnoreCase("newuser")).isFalse();
        assertThat(requestXml(promote)).isEqualTo(406);
        assertThat(userRepository.findById(currentUser.getId()).orElseThrow().getRole()).isEqualTo(Role.USER);
    }

    @Test
    void unsupportedResponseFormatCannotChangeResources() throws Exception {
        String username = currentUser.getUsername();
        var warrior = createCharacter("Artur", "WARRIOR");
        var damage = callBuilder("POST", "/characters/" + warrior.getId() + "/damage",
                username, PASSWORD, "{\"amount\":30}");
        var create = callBuilder("POST", "/items", username, PASSWORD,
                "{\"name\":\"Sword\",\"kind\":\"SWORD\",\"power\":10}");

        assertThat(requestXml(damage)).isEqualTo(406);
        assertThat(characterRepository.findById(warrior.getId()).orElseThrow().getHp()).isEqualTo(120);
        assertThat(requestXml(create)).isEqualTo(406);
        assertThat(itemRepository.count()).isZero();
    }

    private int requestXml(HttpRequest request) throws Exception {
        var xmlRequest = HttpRequest.newBuilder(request, (name, value) -> true)
                .header("Accept", "application/xml").build();
        return http.send(xmlRequest, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"username\":12345,\"password\":\"password123\"}",
            "{\"username\":\"newuser\",\"password\":12345678}",
            "{\"username\":\"newuser\",\"password\":\"😀😀😀😀\"}"
    })
    void invalidCredentialsCannotRegisterAnAccount(String body) throws Exception {
        long before = userRepository.count();
        assertThat(call("POST", "/auth/register", null, null, body).statusCode()).isEqualTo(400);
        assertThat(userRepository.count()).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.8", "\"2\"", "true", "\"\""})
    void numericFieldsRequireJsonIntegers(String value) throws Exception {
        String username = currentUser.getUsername();
        var warrior = createCharacter("Artur", "WARRIOR");
        String path = "/characters/" + warrior.getId();
        var change = call("PUT", path, username, PASSWORD,
                "{\"name\":\"Renamed\",\"kind\":\"WARRIOR\",\"level\":" + value + "}");
        var damage = call("POST", path + "/damage", username, PASSWORD, "{\"amount\":" + value + "}");
        var item = call("POST", "/items", username, PASSWORD,
                "{\"name\":\"Sword\",\"kind\":\"SWORD\",\"power\":" + value + "}");

        assertThat(change.statusCode()).isEqualTo(400);
        assertThat(damage.statusCode()).isEqualTo(400);
        assertThat(item.statusCode()).isEqualTo(400);
        var stored = characterRepository.findById(warrior.getId()).orElseThrow();
        assertThat(stored.getName()).isEqualTo("Artur");
        assertThat(stored.getLevel()).isEqualTo(1);
        assertThat(stored.getHp()).isEqualTo(120);
        assertThat(itemRepository.count()).isZero();
    }

    @Test
    void adminCanChangeRoleAndEnabledTogether() throws Exception {
        createAdmin("root");
        var response = call("PATCH", "/admin/users/" + currentUser.getId(), "root", PASSWORD,
                "{\"role\":\"ADMIN\",\"enabled\":false}");

        assertThat(response.statusCode()).isEqualTo(200);
        AppUser updated = userRepository.findById(currentUser.getId()).orElseThrow();
        assertThat(updated.getRole()).isEqualTo(Role.ADMIN);
        assertThat(updated.isEnabled()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"role\":1}", "{\"role\":0}", "{\"role\":\"1\"}", "{\"role\":true}",
            "{\"role\":\"UNKNOWN\"}", "{\"role\":[]}", "{\"role\":1.0}",
            "{\"enabled\":2}", "{\"enabled\":1}", "{\"enabled\":0}",
            "{\"enabled\":\"true\"}", "{\"enabled\":\"false\"}", "{\"enabled\":{}}",
            "{\"role\":1,\"enabled\":true}", "{\"role\":\"ADMIN\",\"enabled\":2}",
            "{\"role\":null,\"enabled\":true}", "{\"role\":\"ADMIN\",\"enabled\":null}",
            "{\"role\":1,\"role\":\"ADMIN\"}", "{\"enabled\":false,\"enabled\":true}",
            "{\"role\":\"ADMIN\"} {\"enabled\":true}"
    })
    void invalidAdminPatchLeavesBothFieldsUnchanged(String body) throws Exception {
        createAdmin("root");
        currentUser.setEnabled(false);
        userRepository.save(currentUser);

        var response = call("PATCH", "/admin/users/" + currentUser.getId(), "root", PASSWORD, body);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        AppUser unchanged = userRepository.findById(currentUser.getId()).orElseThrow();
        assertThat(unchanged.getRole()).isEqualTo(Role.USER);
        assertThat(unchanged.isEnabled()).isFalse();
    }

    @Test
    void adminsCannotDisableEachOtherConcurrently() throws Exception {
        UUID targetId = raceAdmins("PATCH", "{\"enabled\":false}");
        AppUser disabled = userRepository.findById(targetId).orElseThrow();
        assertThat(disabled.isEnabled()).isFalse();
        assertThat(disabled.getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void adminsCannotDemoteEachOtherConcurrently() throws Exception {
        UUID targetId = raceAdmins("PATCH", "{\"role\":\"USER\"}");
        AppUser demoted = userRepository.findById(targetId).orElseThrow();
        assertThat(demoted.isEnabled()).isTrue();
        assertThat(demoted.getRole()).isEqualTo(Role.USER);
    }

    @Test
    void adminsCannotDeleteEachOtherConcurrently() throws Exception {
        UUID targetId = raceAdmins("DELETE", null);
        assertThat(userRepository.findById(targetId)).isEmpty();
    }

    private UUID raceAdmins(String method, String body) throws Exception {
        AppUser first = createAdmin("first");
        AppUser second = createAdmin("second");
        var firstRequest = callBuilder(method, "/admin/users/" + second.getId(), "first", PASSWORD, body);
        var secondRequest = callBuilder(method, "/admin/users/" + first.getId(), "second", PASSWORD, body);

        var firstResponse = http.sendAsync(firstRequest, HttpResponse.BodyHandlers.ofString());
        var secondResponse = http.sendAsync(secondRequest, HttpResponse.BodyHandlers.ofString());
        CompletableFuture.allOf(firstResponse, secondResponse).join();

        int success = method.equals("DELETE") ? 204 : 200;
        int firstStatus = firstResponse.join().statusCode();
        int secondStatus = secondResponse.join().statusCode();
        assertThat(new int[]{firstStatus, secondStatus}).containsOnlyOnce(success);
        boolean firstWon = firstStatus == success;
        // Запрос мог пройти аутентификацию до отзыва прав (403) или прийти уже после блокировки/удаления (401).
        assertThat(firstWon ? secondStatus : firstStatus).isIn(401, 403);
        AppUser winner = firstWon ? first : second;
        assertThat(userRepository.findAll())
                .filteredOn(user -> user.isAdmin() && user.isEnabled())
                .extracting(AppUser::getId).containsExactly(winner.getId());
        assertThat(call("GET", "/admin/users", winner.getUsername(), PASSWORD, null).statusCode()).isEqualTo(200);
        return firstWon ? second.getId() : first.getId();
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
