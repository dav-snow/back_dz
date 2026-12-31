package app.service;

import app.domain.AppUser;
import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import app.domain.Role;
import org.junit.jupiter.api.Test;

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
class AccessControlServiceTest extends GameServiceTestBase {

    private final AppUser bob = new AppUser("bob", "hash", Role.USER);

    // ------------------------------------------------------------ обычный пользователь

    @Test
    void regularUserCannotReadForeignCharacter() {
        Character bobsMage = new Character("Merlin", CharacterKind.MAGE, bob);
        when(characters.findById(bobsMage.getId())).thenReturn(Optional.of(bobsMage));

        assertForbidden(() -> service.getCharacter(actor, bobsMage.getId().toString()));
    }

    @Test
    void regularUserCannotUpdateOrDeleteForeignCharacter() {
        Character bobsWarrior = new Character("Artur", CharacterKind.WARRIOR, bob);
        when(characters.findByIdForUpdate(bobsWarrior.getId())).thenReturn(Optional.of(bobsWarrior));

        assertForbidden(() -> service.updateCharacter(
                actor, bobsWarrior.getId().toString(), "Hacked", "MAGE", 99));
        assertForbidden(() -> service.deleteCharacter(actor, bobsWarrior.getId().toString()));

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

        assertForbidden(() -> service.damage(actor, bobsWarrior.getId().toString(), 50));
        assertForbidden(() -> service.unequip(actor, bobsWarrior.getId().toString(), "weapon"));

        assertThat(bobsWarrior.getHp()).isEqualTo(120);
        assertThat(sword.getWearer()).isSameAs(bobsWarrior);
    }

    @Test
    void regularUserCannotEquipForeignItem() {
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        GameItem bobsSword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, bob);
        when(characters.findByIdForUpdate(aliceWarrior.getId())).thenReturn(Optional.of(aliceWarrior));
        when(items.findByIdForUpdate(bobsSword.getId())).thenReturn(Optional.of(bobsSword));

        assertForbidden(() -> service.equip(
                actor, aliceWarrior.getId().toString(), bobsSword.getId().toString()));

        assertThat(bobsSword.isFree()).isTrue();
        assertThat(aliceWarrior.getItems()).isEmpty();
        assertThat(aliceWarrior.equippedIn(app.domain.Slot.WEAPON)).isEmpty();
    }

    @Test
    void regularUserCannotUseForeignPotion() {
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        aliceWarrior.takeDamage(50);
        GameItem bobsPotion = new GameItem("Potion", ItemKind.POTION, ItemRarity.COMMON, 40, bob);
        when(characters.findByIdForUpdate(aliceWarrior.getId())).thenReturn(Optional.of(aliceWarrior));
        when(items.findByIdForUpdate(bobsPotion.getId())).thenReturn(Optional.of(bobsPotion));

        assertForbidden(() -> service.useItem(
                actor, aliceWarrior.getId().toString(), bobsPotion.getId().toString()));

        assertThat(aliceWarrior.getHp()).isEqualTo(70);
        verify(items, never()).delete(any(GameItem.class));
    }

    @Test
    void regularUserCannotReadUpdateOrDeleteForeignItem() {
        GameItem bobsSword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, bob);
        when(items.findById(bobsSword.getId())).thenReturn(Optional.of(bobsSword));
        when(items.findByIdForUpdate(bobsSword.getId())).thenReturn(Optional.of(bobsSword));

        assertForbidden(() -> service.getItem(actor, bobsSword.getId().toString()));
        assertForbidden(() -> service.updateItem(
                actor, bobsSword.getId().toString(), "Hacked", "SWORD", "EPIC", 999));
        assertForbidden(() -> service.deleteItem(actor, bobsSword.getId().toString()));

        assertThat(bobsSword.getName()).isEqualTo("Sword");
        assertThat(bobsSword.getPower()).isEqualTo(10);
        verify(items, never()).delete(any(GameItem.class));
    }

    @Test
    void regularUserCannotTransferItemToForeignCharacter() {
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        Character bobsWarrior = new Character("Lancelot", CharacterKind.WARRIOR, bob);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        sword.equipTo(aliceWarrior);
        aliceWarrior.getItems().add(sword);
        when(characters.findByIdForUpdate(aliceWarrior.getId())).thenReturn(Optional.of(aliceWarrior));
        when(characters.findByIdForUpdate(bobsWarrior.getId())).thenReturn(Optional.of(bobsWarrior));

        assertForbidden(() -> service.transferItem(
                actor, aliceWarrior.getId().toString(), sword.getId().toString(),
                bobsWarrior.getId().toString()));

        // Отказ случился до снятия предмета: ни flush, ни изменения владельца не было.
        verify(items, never()).flush();
        assertThat(sword.getWearer()).isSameAs(aliceWarrior);
        assertThat(sword.getOwner()).isSameAs(actor);
        assertThat(aliceWarrior.getItems()).containsExactly(sword);
        assertThat(bobsWarrior.getItems()).isEmpty();
    }

    @Test
    void regularUserListsOnlyOwnCharacters() {
        when(characters.findByOwner_Id(actor.getId())).thenReturn(List.of());

        service.listCharacters(actor, null);

        verify(characters).findByOwner_Id(actor.getId());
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
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        Character bobsWarrior = new Character("Lancelot", CharacterKind.WARRIOR, bob);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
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
        GameItem aliceSword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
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
        Character aliceWarrior = new Character("Artur", CharacterKind.WARRIOR, actor);

        assertForbidden(() -> service.damage(null, aliceWarrior.getId().toString(), 10));
        assertThat(aliceWarrior.getHp()).isEqualTo(120);
        verifyNoInteractions(characters, items);
    }

    @Test
    void revokedAccessIsCheckedBeforeReadingOrChangingResources() {
        when(users.findActiveForShare(admin.getId(), Role.ADMIN)).thenReturn(Optional.empty());
        when(users.findActiveForShare(actor.getId(), Role.USER)).thenReturn(Optional.empty());

        assertForbidden(() -> service.listCharacters(admin, null));
        assertForbidden(() -> service.listItems(actor, null, null, null));
        assertForbidden(() -> service.createCharacter(actor, "Artur", "WARRIOR", 1));
        assertForbidden(() -> service.createItem(actor, "Sword", "SWORD", "RARE", 7));
        assertForbidden(() -> service.deleteCharacter(admin, bob.getId().toString()));
        verifyNoInteractions(characters, items);
    }

    private void assertForbidden(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.FORBIDDEN));
    }
}
