package app.integration;

import app.domain.AppUser;
import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.Role;
import app.service.AdminService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Новая модель доступа на реальной базе: SQL-фильтры по владельцу, отказ в
 * доступе к чужим ресурсам без изменения данных, обход и управление для
 * администратора.
 */
class OwnershipIntegrationTest extends DatabaseTest {

    @Autowired
    private AdminService adminService;

    @Test
    void staleAdminCannotAccessForeignResourcesAfterDemotion() {
        AppUser first = createAdmin("first");
        AppUser second = createAdmin("second");
        var hero = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "RARE", 7);
        adminService.updateUser(first, second.getId().toString(), Role.USER, null);

        assertForbidden(() -> service.damage(second, hero.getId().toString(), 10));
        assertForbidden(() -> service.deleteItem(second, sword.getId().toString()));
        assertForbidden(() -> service.listCharacters(second, null));
        assertForbidden(() -> service.getItem(second, sword.getId().toString()));
        assertForbidden(() -> adminService.listUsers(second));
        assertForbidden(() -> adminService.getUser(second, currentUser.getId().toString()));
        assertThat(characterRepository.findById(hero.getId()).orElseThrow().getHp()).isEqualTo(120);
        assertThat(itemRepository.findById(sword.getId())).isPresent();
    }

    @Test
    void disabledUserCannotUsePreviousAuthenticationForOwnResources() {
        var hero = createCharacter("Artur", "WARRIOR");
        AppUser admin = createAdmin("root");
        adminService.updateUser(admin, currentUser.getId().toString(), null, false);

        assertForbidden(() -> service.getCharacter(currentUser, hero.getId().toString()));
        assertForbidden(() -> service.deleteCharacter(currentUser, hero.getId().toString()));
        assertForbidden(() -> createItem("Sword", "SWORD", "COMMON", 7));
        assertThat(characterRepository.findById(hero.getId())).isPresent();
        assertThat(itemRepository.count()).isZero();
    }

    @Test
    void deletedUserCannotCreateResourcesUnderReusedUsername() {
        AppUser admin = createAdmin("root");
        adminService.deleteUser(admin, currentUser.getId().toString());
        registerUser(currentUser.getUsername());

        assertForbidden(() -> createCharacter("Artur", "WARRIOR"));
        assertThat(characterRepository.count()).isZero();
    }

    @Test
    void listsOnlyOwnResourcesAndAdminSeesEverything() {
        AppUser alice = registerUser("alice");
        AppUser bob = registerUser("bob");
        var aliceWarrior = createCharacter(alice, "Artur", "WARRIOR");
        var bobWarrior = createCharacter(bob, "Lancelot", "WARRIOR");
        var aliceSword = createItem(alice, "Alice sword", "SWORD", "COMMON", 10);
        var bobSword = createItem(bob, "Bob sword", "SWORD", "COMMON", 10);
        equip(alice, aliceWarrior.getId().toString(), aliceSword.getId().toString());
        equip(bob, bobWarrior.getId().toString(), bobSword.getId().toString());

        assertThat(service.listCharacters(alice, null))
                .extracting(Character::getId)
                .containsExactly(aliceWarrior.getId());
        assertThat(service.listCharacters(bob, null))
                .extracting(Character::getId)
                .containsExactly(bobWarrior.getId());
        assertThat(service.listItems(alice, null, null, null))
                .extracting(GameItem::getId)
                .containsExactly(aliceSword.getId());
        assertThat(service.listItems(bob, null, null, null))
                .extracting(GameItem::getId)
                .containsExactly(bobSword.getId());
        assertThat(service.listItems(alice, null, null, false))
                .extracting(GameItem::getId)
                .containsExactly(aliceSword.getId());
        assertThat(service.listItems(alice, null, null, true)).isEmpty();

        AppUser admin = createAdmin("root");
        assertThat(service.listCharacters(admin, null))
                .extracting(Character::getId)
                .containsExactlyInAnyOrder(aliceWarrior.getId(), bobWarrior.getId());
        assertThat(service.listCharacters(admin, "WARRIOR"))
                .extracting(Character::getId)
                .containsExactlyInAnyOrder(aliceWarrior.getId(), bobWarrior.getId());
        assertThat(service.listItems(admin, null, null, null))
                .extracting(GameItem::getId)
                .containsExactlyInAnyOrder(aliceSword.getId(), bobSword.getId());
    }

    @Test
    void foreignResourceOperationsAreForbiddenAndLeaveDataUnchanged() {
        AppUser alice = registerUser("alice");
        AppUser bob = registerUser("bob");
        var bobsWarrior = createCharacter(bob, "Lancelot", "WARRIOR");
        var bobsSword = createItem(bob, "Bob sword", "SWORD", "COMMON", 10);
        equip(bob, bobsWarrior.getId().toString(), bobsSword.getId().toString());
        var bobsPotion = createItem(bob, "Bob potion", "POTION", "COMMON", 40);

        // Урон, чтобы персонажа можно было лечить зельем.
        service.damage(bob, bobsWarrior.getId().toString(), 50);

        assertForbidden(() -> service.getCharacter(alice, bobsWarrior.getId().toString()));
        assertForbidden(() -> service.updateCharacter(
                alice, bobsWarrior.getId().toString(), "Hacked", "MAGE", 99));
        assertForbidden(() -> service.deleteCharacter(alice, bobsWarrior.getId().toString()));
        assertForbidden(() -> service.damage(alice, bobsWarrior.getId().toString(), 10));
        assertForbidden(() -> service.unequip(alice, bobsWarrior.getId().toString(), "weapon"));
        assertForbidden(() -> service.equip(
                alice, bobsWarrior.getId().toString(), bobsSword.getId().toString()));
        assertForbidden(() -> service.useItem(
                alice, bobsWarrior.getId().toString(), bobsPotion.getId().toString()));
        assertForbidden(() -> service.getItem(alice, bobsSword.getId().toString()));
        assertForbidden(() -> service.updateItem(
                alice, bobsSword.getId().toString(), "Hacked", "SWORD", "EPIC", 999));
        assertForbidden(() -> service.deleteItem(alice, bobsSword.getId().toString()));

        var storedCharacter = characterRepository.findById(bobsWarrior.getId()).orElseThrow();
        assertThat(storedCharacter.getName()).isEqualTo("Lancelot");
        assertThat(storedCharacter.getKind()).isEqualTo(CharacterKind.WARRIOR);
        assertThat(storedCharacter.getHp()).isEqualTo(70);
        assertThat(storedCharacter.getLevel()).isEqualTo(1);

        var storedSword = itemRepository.findById(bobsSword.getId()).orElseThrow();
        assertThat(storedSword.getName()).isEqualTo("Bob sword");
        assertThat(storedSword.getPower()).isEqualTo(10);
        assertThat(storedSword.getWearer().getId()).isEqualTo(bobsWarrior.getId());
        assertThat(itemRepository.findById(bobsPotion.getId())).isPresent();
    }

    @Test
    void regularUserCannotTransferToForeignCharacter() {
        AppUser alice = registerUser("alice");
        AppUser bob = registerUser("bob");
        var aliceWarrior = createCharacter(alice, "Artur", "WARRIOR");
        var bobWarrior = createCharacter(bob, "Lancelot", "WARRIOR");
        var sword = createItem(alice, "Sword", "SWORD", "COMMON", 10);
        equip(alice, aliceWarrior.getId().toString(), sword.getId().toString());

        assertForbidden(() -> service.transferItem(
                alice, aliceWarrior.getId().toString(), sword.getId().toString(),
                bobWarrior.getId().toString()));

        var stored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(stored.getWearer().getId()).isEqualTo(aliceWarrior.getId());
        assertThat(stored.getOwner().getId()).isEqualTo(alice.getId());
        assertThat(characterRepository.findById(bobWarrior.getId()).orElseThrow().getItems()).isEmpty();
    }

    @Test
    void adminTransfersItemToAnotherUserAndOwnershipFollows() {
        AppUser alice = registerUser("alice");
        AppUser bob = registerUser("bob");
        AppUser admin = createAdmin("root");
        var aliceWarrior = createCharacter(alice, "Artur", "WARRIOR");
        var bobWarrior = createCharacter(bob, "Lancelot", "WARRIOR");
        var sword = createItem(alice, "Sword", "SWORD", "COMMON", 10);
        equip(alice, aliceWarrior.getId().toString(), sword.getId().toString());

        service.transferItem(
                admin, aliceWarrior.getId().toString(), sword.getId().toString(),
                bobWarrior.getId().toString());

        var stored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(stored.getOwner().getId()).isEqualTo(bob.getId());
        assertThat(stored.getWearer().getId()).isEqualTo(bobWarrior.getId());
        assertThat(characterRepository.findById(aliceWarrior.getId()).orElseThrow().getItems()).isEmpty();
        assertThat(characterRepository.findById(bobWarrior.getId()).orElseThrow().getItems())
                .extracting(GameItem::getId)
                .containsExactly(sword.getId());
        assertForbidden(() -> service.getItem(alice, sword.getId().toString()));
        assertThat(service.getItem(bob, sword.getId().toString()).getId()).isEqualTo(sword.getId());
    }

    @Test
    void adminDeleteUserCascadesResources() {
        AppUser carol = registerUser("carol");
        AppUser admin = createAdmin("root");
        var carolWarrior = createCharacter(carol, "Carol", "WARRIOR");
        var sword = createItem(carol, "Sword", "SWORD", "COMMON", 10);
        equip(carol, carolWarrior.getId().toString(), sword.getId().toString());

        adminService.deleteUser(admin, carol.getId().toString());

        assertThat(userRepository.findById(carol.getId())).isEmpty();
        assertThat(characterRepository.findById(carolWarrior.getId())).isEmpty();
        assertThat(itemRepository.findById(sword.getId())).isEmpty();
    }

    @Test
    void adminRoleAndBlockArePersisted() {
        AppUser carol = registerUser("carol");
        AppUser admin = createAdmin("root");

        adminService.updateUser(admin, carol.getId().toString(), Role.ADMIN, false);

        var stored = userRepository.findById(carol.getId()).orElseThrow();
        assertThat(stored.getRole()).isEqualTo(Role.ADMIN);
        assertThat(stored.isEnabled()).isFalse();
        assertThat(userRepository.findByUsernameIgnoreCase("carol").orElseThrow().isEnabled()).isFalse();
    }

    private void assertForbidden(Runnable action) {
        Throwable error = catchThrowable(action::run);
        assertThat(error)
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.FORBIDDEN));
    }
}
