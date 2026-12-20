package app.domain;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Поведение самой сущности, без сервиса, репозиториев и Spring.
class CharacterTest {

    private static AppUser user(String username) {
        return new AppUser(username, "hash", Role.USER);
    }

    private static GameItem sword(AppUser owner) {
        return new GameItem("Меч", ItemKind.SWORD, ItemRarity.COMMON, 10, owner);
    }

    @Test
    void newCharacterHasFullHpAndFirstLevel() {
        AppUser owner = user("alice");
        Character warrior = new Character("Артур", CharacterKind.WARRIOR, owner);
        Character mage = new Character("Мерлин", CharacterKind.MAGE, owner);

        assertEquals(120, warrior.getHp());
        assertEquals(120, warrior.getMaxHp());
        assertEquals(80, mage.getHp());
        assertEquals(80, mage.getMaxHp());
        assertEquals(1, warrior.getLevel());
        assertSame(owner, warrior.getOwner());
    }

    @Test
    void characterRequiresOwner() {
        assertThrows(IllegalArgumentException.class,
                () -> new Character("Артур", CharacterKind.WARRIOR, null));
    }

    @Test
    void takeDamageReducesHp() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR, user("alice"));

        warrior.takeDamage(30);

        assertEquals(90, warrior.getHp());
    }

    @Test
    void takeDamageDoesNotGoBelowZero() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR, user("alice"));

        warrior.takeDamage(500);

        assertEquals(0, warrior.getHp());
    }

    @Test
    void healRestoresHp() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR, user("alice"));
        warrior.takeDamage(50);

        warrior.heal(20);

        assertEquals(90, warrior.getHp());
    }

    @Test
    void healDoesNotExceedMaxHp() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR, user("alice"));
        warrior.takeDamage(10);

        warrior.heal(500);

        assertEquals(120, warrior.getHp());
    }

    @Test
    void setKindClampsHpToNewMax() {
        Character warrior = new Character("Артур", CharacterKind.WARRIOR, user("alice"));

        warrior.setKind(CharacterKind.MAGE);

        assertEquals(80, warrior.getHp());
        assertEquals(80, warrior.getMaxHp());
    }

    @Test
    void setKindKeepsHpWhenItFits() {
        Character mage = new Character("Мерлин", CharacterKind.MAGE, user("alice"));
        mage.takeDamage(50);

        mage.setKind(CharacterKind.WARRIOR);

        assertEquals(30, mage.getHp());
        assertEquals(120, mage.getMaxHp());
    }

    @Test
    void equippedInFindsItemBySlot() {
        AppUser owner = user("alice");
        Character warrior = new Character("Артур", CharacterKind.WARRIOR, owner);
        GameItem sword = sword(owner);
        sword.equipTo(warrior);
        warrior.getItems().add(sword);

        Optional<GameItem> found = warrior.equippedIn(Slot.WEAPON);

        assertTrue(found.isPresent());
        assertSame(sword, found.get());
        assertTrue(warrior.equippedIn(Slot.ARMOR).isEmpty());
    }

    @Test
    void unequippedItemIsFree() {
        AppUser owner = user("alice");
        Character warrior = new Character("Артур", CharacterKind.WARRIOR, owner);
        GameItem sword = sword(owner);
        sword.equipTo(warrior);

        assertFalse(sword.isFree());
        assertSame(warrior, sword.getWearer());

        sword.unequip();

        assertTrue(sword.isFree());
        assertEquals(null, sword.getEquippedSlot());
        assertEquals(null, sword.getWearer());
    }

    @Test
    void itemCanOnlyBeEquippedByCharacterOfSameUser() {
        AppUser alice = user("alice");
        AppUser bob = user("bob");
        Character aliceWarrior = new Character("Артур", CharacterKind.WARRIOR, alice);
        Character bobWarrior = new Character("Боб", CharacterKind.WARRIOR, bob);
        GameItem sword = sword(alice);

        GameException error = assertThrows(GameException.class, () -> sword.equipTo(bobWarrior));

        assertEquals(GameException.Type.CONFLICT, error.getType());
        assertTrue(sword.isFree());
        assertEquals(null, bobWarrior.equippedIn(Slot.WEAPON).orElse(null));
        sword.equipTo(aliceWarrior);
        assertSame(aliceWarrior, sword.getWearer());
    }

    @Test
    void ownerCanBeChangedOnlyForFreeItem() {
        AppUser alice = user("alice");
        AppUser bob = user("bob");
        Character aliceWarrior = new Character("Артур", CharacterKind.WARRIOR, alice);
        GameItem sword = sword(alice);

        sword.assignOwner(bob);
        assertSame(bob, sword.getOwner());

        sword.equipTo(new Character("Боб", CharacterKind.WARRIOR, bob));
        GameException error = assertThrows(GameException.class, () -> sword.assignOwner(alice));
        assertEquals(GameException.Type.CONFLICT, error.getType());
        assertSame(bob, sword.getOwner());
    }
}
