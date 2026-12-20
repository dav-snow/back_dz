package app.integration;

import app.web.dto.CharacterDetailsResponse;
import app.web.dto.CharacterResponse;
import app.web.dto.ItemResponse;
import app.web.dto.ItemWithOwnerResponse;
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
            equip(character.getId().toString(), item.getId().toString());
        }

        QueryCounter.reset();
        // Сервис возвращает сущности, контроллер после закрытия транзакции
        // собирает из них ответ: ленивые связи должны быть уже загружены.
        var found = service.listCharacters(currentUser, null);
        var details = found.stream().map(CharacterDetailsResponse::of).toList();

        assertThat(details).hasSize(40);
        assertThat(details).allSatisfy(character -> assertThat(character.items()).hasSize(1));
        // Не полагаемся на порядок строк из базы (он не задан ORDER BY).
        assertThat(details)
                .flatExtracting(CharacterDetailsResponse::items)
                .extracting(CharacterDetailsResponse.EquippedItemView::name)
                .contains("Sword 0", "Staff 1", "Sword 38", "Staff 39");
        // Один запрос на персонажей с join fetch (второй может уйти на служебное
        // чтение), но точно не 40.
        assertThat(QueryCounter.count()).isLessThanOrEqualTo(2);
    }

    @Test
    void detailedItemListDoesNotQueryOwnerPerItem() {
        for (int i = 0; i < 20; i++) {
            var character = createCharacter("Hero " + i, "WARRIOR");
            var item = createItem("Worn sword " + i, "SWORD", "COMMON", 10);
            equip(character.getId().toString(), item.getId().toString());
        }
        for (int i = 0; i < 20; i++) {
            createItem("Free sword " + i, "SWORD", "COMMON", 10);
        }

        QueryCounter.reset();
        var found = service.listItems(currentUser, null, null, null);
        var items = found.stream().map(ItemWithOwnerResponse::of).toList();

        assertThat(items).hasSize(40);
        assertThat(items.stream().filter(item -> item.owner() == null)).hasSize(20);
        assertThat(items.stream()
                .filter(item -> item.owner() != null)
                .map(item -> item.owner().name())
                .toList())
                .allMatch(name -> name.startsWith("Hero"));
        assertThat(QueryCounter.count()).isLessThanOrEqualTo(2);
    }

    @Test
    void deletingCharacterFreesItemsInsteadOfBreakingReferences() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.getId().toString(), sword.getId().toString());

        service.deleteCharacter(currentUser, warrior.getId().toString());

        var stored = itemRepository.findById(sword.getId()).orElseThrow();
        assertThat(stored.getWearer()).isNull();
        assertThat(stored.getEquippedSlot()).isNull();
        assertThat(characterRepository.findById(warrior.getId())).isEmpty();
    }

    @Test
    void mappingEntitiesAfterTransactionUsesNoLazyQueries() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        equip(warrior.getId().toString(), sword.getId().toString());

        var updatedCharacter = service.updateCharacter(
                currentUser, warrior.getId().toString(), "Artur II", "WARRIOR", 3);
        QueryCounter.reset();
        var characterBody = CharacterDetailsResponse.of(updatedCharacter);

        assertThat(QueryCounter.count()).isZero();
        assertThat(characterBody.level()).isEqualTo(3);
        assertThat(characterBody.items()).hasSize(1);

        var damaged = service.damage(currentUser, warrior.getId().toString(), 20);
        QueryCounter.reset();
        var damagedBody = CharacterResponse.of(damaged);

        assertThat(QueryCounter.count()).isZero();
        assertThat(damagedBody.equipped()).containsKey("WEAPON");

        var updatedItem = service.updateItem(
                currentUser, sword.getId().toString(), "Sharp sword", "SWORD", "RARE", 15);
        QueryCounter.reset();
        var itemBody = ItemResponse.of(updatedItem);

        assertThat(QueryCounter.count()).isZero();
        assertThat(itemBody.ownerName()).isEqualTo("Artur II");
    }
}
