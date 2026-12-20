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

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ItemServiceTest {

    @Mock
    private CharacterRepository characters;

    @Mock
    private GameItemRepository items;

    private GameService service;
    private AppUser actor;

    @BeforeEach
    void setUp() {
        service = new GameService(characters, items);
        actor = new AppUser("alice", "hash", Role.USER);
    }

    @Test
    void createsItemWithDefaultRarityAndCurrentUserAsOwner() {
        when(items.save(any(GameItem.class))).thenAnswer(invocation -> invocation.getArgument(0));

        GameItem created = service.createItem(actor, "Sword", "SWORD", null, 10);

        assertThat(created.getKind()).isEqualTo(ItemKind.SWORD);
        assertThat(created.getRarity()).isEqualTo(ItemRarity.COMMON);
        assertThat(created.getWearer()).isNull();
        assertThat(created.getOwner()).isSameAs(actor);
    }

    @Test
    void rejectsMissingPower() {
        assertThatThrownBy(() -> service.createItem(actor, "Sword", "SWORD", "COMMON", null))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("power");
    }

    @Test
    void rejectsPowerOutOfRange() {
        assertThatThrownBy(() -> service.createItem(actor, "Sword", "SWORD", "COMMON", 0))
                .isInstanceOf(GameException.class);
        assertThatThrownBy(() -> service.createItem(actor, "Sword", "SWORD", "COMMON", 1001))
                .isInstanceOf(GameException.class);
    }

    @Test
    void rejectsUnknownKind() {
        assertThatThrownBy(() -> service.createItem(actor, "Sword", "AXE", "COMMON", 10))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Неизвестный тип");
    }

    @Test
    void updatesMutableFields() {
        GameItem item = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        when(items.findById(item.getId())).thenReturn(Optional.of(item));

        GameItem updated = service.updateItem(
                actor, item.getId().toString(), "Sharp sword", "SWORD", "EPIC", 30);

        assertThat(updated.getName()).isEqualTo("Sharp sword");
        assertThat(updated.getRarity()).isEqualTo(ItemRarity.EPIC);
        assertThat(updated.getPower()).isEqualTo(30);
    }

    @Test
    void rejectsKindChange() {
        GameItem item = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        when(items.findById(item.getId())).thenReturn(Optional.of(item));

        assertThatThrownBy(() ->
                service.updateItem(actor, item.getId().toString(), "Sword", "STAFF", "COMMON", 10))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Тип предмета менять нельзя");
    }

    @Test
    void rejectsDeletingWornItem() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        GameItem item = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        item.equipTo(warrior);
        when(items.findByIdForUpdate(item.getId())).thenReturn(Optional.of(item));

        assertThatThrownBy(() -> service.deleteItem(actor, item.getId().toString()))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("экипированный");
    }

    @Test
    void deletesFreeItem() {
        GameItem item = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        when(items.findByIdForUpdate(item.getId())).thenReturn(Optional.of(item));

        service.deleteItem(actor, item.getId().toString());

        verify(items).delete(item);
    }
}
