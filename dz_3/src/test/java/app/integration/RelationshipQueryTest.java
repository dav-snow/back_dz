package app.integration;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверки загрузки связанных данных: список из нескольких десятков объектов
 * должен обходиться без запроса на каждый элемент.
 */
class RelationshipQueryTest extends DatabaseTest {

    @Test
    void detailedCharacterListDoesNotQueryItemsPerCharacter() {
        for (int i = 0; i < 40; i++) {
            boolean warrior = i % 2 == 0;
            var character = createCharacter("Hero " + i, warrior ? "WARRIOR" : "MAGE");
            var item = warrior
                    ? createItem("Sword " + i, "SWORD", "COMMON", 10)
                    : createItem("Staff " + i, "STAFF", "RARE", 12);
            equip(character.id(), item.id());
        }

        QueryCounter.reset();
        var details = service.listCharacterDetails(null);

        assertThat(details).hasSize(40);
        assertThat(details).allSatisfy(character -> assertThat(character.items()).hasSize(1));
        assertThat(details.get(0).items().get(0).name()).isEqualTo("Sword 0");
        // Один запрос на персонажей с join fetch (второй может уйти на служебное
        // чтение), но точно не 40.
        assertThat(QueryCounter.count()).isLessThanOrEqualTo(2);
    }

    @Test
    void detailedItemListDoesNotQueryOwnerPerItem() {
        for (int i = 0; i < 20; i++) {
            var character = createCharacter("Hero " + i, "WARRIOR");
            var item = createItem("Worn sword " + i, "SWORD", "COMMON", 10);
            equip(character.id(), item.id());
        }
        for (int i = 0; i < 20; i++) {
            createItem("Free sword " + i, "SWORD", "COMMON", 10);
        }

        QueryCounter.reset();
        var items = service.listItemsWithOwner(null, null, null);

        assertThat(items).hasSize(40);
        assertThat(items.stream().filter(item -> item.owner() == null)).hasSize(20);
        assertThat(items.stream()
                .filter(item -> item.owner() != null)
                .findFirst()
                .orElseThrow()
                .owner()
                .name()).startsWith("Hero");
        assertThat(QueryCounter.count()).isLessThanOrEqualTo(2);
    }

    @Test
    void deletingCharacterFreesItemsInsteadOfBreakingReferences() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.id(), sword.id());

        service.deleteCharacter(warrior.id());

        var stored = itemRepository.findById(UUID.fromString(sword.id())).orElseThrow();
        assertThat(stored.getOwner()).isNull();
        assertThat(stored.getEquippedSlot()).isNull();
        assertThat(characterRepository.findById(UUID.fromString(warrior.id()))).isEmpty();
    }
}
