package app.service;

import app.domain.AppUser;
import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import app.domain.Role;
import app.repository.CharacterRepository;
import app.repository.GameItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Правила доступа к чужим ресурсам на уровне сервиса, без Spring-контекста.
 * Проверяется и отказ (данные не меняются), и обход для администратора.
 */
@ExtendWith(MockitoExtension.class)
class AccessControlServiceTest {

    @Mock
    private CharacterRepository characters;

    @Mock
    private GameItemRepository items;

    private GameService service;
    private AppUser alice;
    private AppUser bob;
    private AppUser admin;

    @BeforeEach
    void setUp() {
        service = new GameService(characters, items);
        alice = new AppUser("alice", "hash", Role.USER);
        bob = new AppUser("bob", "hash", Role.USER);
        admin = new AppUser("root", "hash", Role.ADMIN);
    }

    // ------------------------------------------------------------ обычный пользователь

    @Test
    void regularUserCannotReadForeignCharacter() {
        Character bobsMage = new Character("Merlin", CharacterKind.MAGE, bob);
        when(characters.findById(bobsMage.getId())).thenReturn(Optional.of(bobsMage));

        assertForbidden(() -> service.getCharacter(alice, bobsMage.getId().toString()));
    }

    @Test
    void regularUserCannotUpdateOrDeleteForeignCharacter() {
        Character bobsWarrior = new Character("Artur", CharacterKind.WARRIOR, bob);
        when(characters.findByIdForUpdate(bobsWarrior.getId())).thenReturn(Optional.of(bobsWarrior));

        assertForbidden(() -> service.updateCharacter(
                alice, bobsWarrior.getId().toString(), "Hacked", "MAGE", 99));
        assertForbidden(() -> service.deleteCharacter(alice, bobsWarrior.getId().toString()));

        assertThat(bobsWarrior.getName()).isEqualTo("Artur");
        assertThat(bobsWarrior.getKind()).isEqualTo(CharacterKind.WARRIOR);
        assertThat(bobsWarrior.getLevel()).isEqualTo(1);
        verify(characters, never()).delete(any());
    }

    @Test
    void regularUserCannotDamageOrUnequipForeignCharacter() {
        Character bobsWarrior = new Character("Artur", CharacterKind.WARRIOR, bob);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, bob);
        sword.equipTo(bobsWarrior);
        bobsWarrior.getItems().add(sword);
        when(characters.findByIdForUpdate(bobsWarrior.getId())).thenReturn(Optional.of(bobsWarrior));

        assertForbidden(() -> service.damage(alice, bobsWarrior.getId().toString(), 50));
        assertForbidden(() -> service.unequip(alice, bobsWarrior.getId().toString(), "weapon"));

        assertThat(bobsWarrior.getHp()).isEqualTo(120);
        assertThat(sword.getWearer()).isSameAs(bobsWarrior);
    }

    @Test
    void regularUserCannotEquipForeignItem() {
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, alice);
        GameItem bobsSword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, bob);
        when(characters.findByIdForUpdate(aliceWarrior.getId())).thenReturn(Optional.of(aliceWarrior));
        when(items.findByIdForUpdate(bobsSword.getId())).thenReturn(Optional.of(bobsSword));

        assertForbidden(() -> service.equip(
                alice, aliceWarrior.getId().toString(), bobsSword.getId().toString()));

        assertThat(bobsSword.isFree()).isTrue();
        assertThat(aliceWarrior.getItems()).isEmpty();
        assertThat(aliceWarrior.equippedIn(app.domain.Slot.WEAPON)).isEmpty();
    }

    @Test
    void regularUserCannotUseForeignPotion() {
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, alice);
        aliceWarrior.takeDamage(50);
        GameItem bobsPotion = new GameItem("Potion", ItemKind.POTION, ItemRarity.COMMON, 40, bob);
        when(characters.findByIdForUpdate(aliceWarrior.getId())).thenReturn(Optional.of(aliceWarrior));
        when(items.findByIdForUpdate(bobsPotion.getId())).thenReturn(Optional.of(bobsPotion));

        assertForbidden(() -> service.useItem(
                alice, aliceWarrior.getId().toString(), bobsPotion.getId().toString()));

        assertThat(aliceWarrior.getHp()).isEqualTo(70);
        verify(items, never()).delete(any(GameItem.class));
    }

    @Test
    void regularUserCannotReadUpdateOrDeleteForeignItem() {
        GameItem bobsSword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, bob);
        when(items.findById(bobsSword.getId())).thenReturn(Optional.of(bobsSword));
        when(items.findByIdForUpdate(bobsSword.getId())).thenReturn(Optional.of(bobsSword));

        assertForbidden(() -> service.getItem(alice, bobsSword.getId().toString()));
        assertForbidden(() -> service.updateItem(
                alice, bobsSword.getId().toString(), "Hacked", "SWORD", "EPIC", 999));
        assertForbidden(() -> service.deleteItem(alice, bobsSword.getId().toString()));

        assertThat(bobsSword.getName()).isEqualTo("Sword");
        assertThat(bobsSword.getPower()).isEqualTo(10);
        verify(items, never()).delete(any(GameItem.class));
    }

    @Test
    void regularUserCannotTransferItemToForeignCharacter() {
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, alice);
        Character bobsWarrior = new Character("Lancelot", CharacterKind.WARRIOR, bob);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, alice);
        sword.equipTo(aliceWarrior);
        aliceWarrior.getItems().add(sword);
        when(characters.findByIdForUpdate(aliceWarrior.getId())).thenReturn(Optional.of(aliceWarrior));
        when(characters.findByIdForUpdate(bobsWarrior.getId())).thenReturn(Optional.of(bobsWarrior));

        assertForbidden(() -> service.transferItem(
                alice, aliceWarrior.getId().toString(), sword.getId().toString(),
                bobsWarrior.getId().toString()));

        // Отказ случился до снятия предмета: ни flush, ни изменения владельца не было.
        verify(items, never()).flush();
        assertThat(sword.getWearer()).isSameAs(aliceWarrior);
        assertThat(sword.getOwner()).isSameAs(alice);
        assertThat(aliceWarrior.getItems()).containsExactly(sword);
        assertThat(bobsWarrior.getItems()).isEmpty();
    }

    @Test
    void regularUserListsOnlyOwnCharacters() {
        when(characters.findByOwner_Id(alice.getId())).thenReturn(List.of());

        service.listCharacters(alice, null);

        verify(characters).findByOwner_Id(alice.getId());
        verify(characters, never()).findAll();
    }

    // ------------------------------------------------------------------ администратор

    @Test
    void adminCanReadAndManageForeignCharacter() {
        Character bobsWarrior = new Character("Artur", CharacterKind.WARRIOR, bob);
        when(characters.findById(bobsWarrior.getId())).thenReturn(Optional.of(bobsWarrior));
        when(characters.findByIdForUpdate(bobsWarrior.getId())).thenReturn(Optional.of(bobsWarrior));

        assertThat(service.getCharacter(admin, bobsWarrior.getId().toString())).isSameAs(bobsWarrior);

        service.updateCharacter(admin, bobsWarrior.getId().toString(), "Renamed", "WARRIOR", null);
        assertThat(bobsWarrior.getName()).isEqualTo("Renamed");

        service.deleteCharacter(admin, bobsWarrior.getId().toString());
        verify(characters).delete(bobsWarrior);
    }

    @Test
    void adminListsAllCharacters() {
        when(characters.findAll()).thenReturn(List.of());

        service.listCharacters(admin, null);

        verify(characters).findAll();
    }

    @Test
    void adminCanUpdateForeignItem() {
        GameItem bobsSword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, bob);
        when(items.findById(bobsSword.getId())).thenReturn(Optional.of(bobsSword));

        service.updateItem(admin, bobsSword.getId().toString(), "Admin sword", "SWORD", "EPIC", 50);

        assertThat(bobsSword.getName()).isEqualTo("Admin sword");
        assertThat(bobsSword.getPower()).isEqualTo(50);
    }

    @Test
    void adminTransferToForeignCharacterMovesItemOwnership() {
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, alice);
        Character bobsWarrior = new Character("Lancelot", CharacterKind.WARRIOR, bob);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, alice);
        sword.equipTo(aliceWarrior);
        aliceWarrior.getItems().add(sword);
        when(characters.findByIdForUpdate(aliceWarrior.getId())).thenReturn(Optional.of(aliceWarrior));
        when(characters.findByIdForUpdate(bobsWarrior.getId())).thenReturn(Optional.of(bobsWarrior));
        when(items.findByIdForUpdate(sword.getId())).thenReturn(Optional.of(sword));

        TransferResult result = service.transferItem(
                admin, aliceWarrior.getId().toString(), sword.getId().toString(),
                bobsWarrior.getId().toString());

        assertThat(result.to()).isSameAs(bobsWarrior);
        assertThat(sword.getOwner()).isSameAs(bob);
        assertThat(sword.getWearer()).isSameAs(bobsWarrior);
        assertThat(aliceWarrior.getItems()).isEmpty();
        assertThat(bobsWarrior.getItems()).containsExactly(sword);
    }

    @Test
    void adminCannotEquipItemOntoCharacterOfDifferentUser() {
        Character bobsWarrior = new Character("Lancelot", CharacterKind.WARRIOR, bob);
        GameItem aliceSword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, alice);
        when(characters.findByIdForUpdate(bobsWarrior.getId())).thenReturn(Optional.of(bobsWarrior));
        when(items.findByIdForUpdate(aliceSword.getId())).thenReturn(Optional.of(aliceSword));

        assertThatThrownBy(() -> service.equip(
                admin, bobsWarrior.getId().toString(), aliceSword.getId().toString()))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.CONFLICT));

        assertThat(aliceSword.isFree()).isTrue();
        assertThat(bobsWarrior.getItems()).isEmpty();
    }

    @Test
    void unauthenticatedActorIsForbidden() {
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, alice);
        when(characters.findByIdForUpdate(aliceWarrior.getId())).thenReturn(Optional.of(aliceWarrior));

        assertForbidden(() -> service.damage(null, aliceWarrior.getId().toString(), 10));
        assertThat(aliceWarrior.getHp()).isEqualTo(120);
        verifyNoInteractions(items);
    }

    private void assertForbidden(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.FORBIDDEN));
    }
}
