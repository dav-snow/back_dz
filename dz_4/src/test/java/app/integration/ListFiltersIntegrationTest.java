package app.integration;

import app.domain.GameItem;
import app.web.dto.CharacterDetailsResponse;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Фильтры списков выполняются в SQL (GameItemSpecifications и производные
 * методы репозитория), а не отсеиванием уже загруженных строк в памяти.
 */
class ListFiltersIntegrationTest extends DatabaseTest {

    @Test
    void filtersItemsByKindRarityAndFreeFlag() {
        var warrior = createCharacter("Artur", "WARRIOR");
        var sword = createItem("Sword", "SWORD", "COMMON", 10);
        var plate = createItem("Plate", "PLATE", "RARE", 8);
        createItem("Potion", "POTION", "COMMON", 20);
        createItem("Staff", "STAFF", "EPIC", 12);
        equip(warrior.getId().toString(), sword.getId().toString());
        equip(warrior.getId().toString(), plate.getId().toString());

        assertThat(service.listItems(currentUser, "SWORD", null, null))
                .extracting(GameItem::getName)
                .containsExactly("Sword");
        assertThat(service.listItems(currentUser, null, "EPIC", null))
                .extracting(GameItem::getName)
                .containsExactly("Staff");
        assertThat(service.listItems(currentUser, null, null, true))
                .extracting(GameItem::getName)
                .containsExactlyInAnyOrder("Potion", "Staff");
        assertThat(service.listItems(currentUser, null, null, false))
                .extracting(GameItem::getName)
                .containsExactlyInAnyOrder("Sword", "Plate");
        assertThat(service.listItems(currentUser, "SWORD", null, true)).isEmpty();
    }

    @Test
    void filtersCharactersByKindAndKeepsItemsLoaded() {
        createCharacter("Artur", "WARRIOR");
        createCharacter("Lancelot", "WARRIOR");
        var mage = createCharacter("Merlin", "MAGE");
        var staff = createItem("Staff", "STAFF", "EPIC", 12);
        equip(mage.getId().toString(), staff.getId().toString());

        var mages = service.listCharacters(currentUser, "MAGE");

        assertThat(mages).extracting(character -> character.getName()).containsExactly("Merlin");
        // Контроллер соберёт подробный ответ уже без транзакции: коллекция
        // предметов должна быть загружена запросом списка.
        var details = mages.stream().map(CharacterDetailsResponse::of).toList();
        assertThat(details.get(0).items()).hasSize(1);
    }
}
