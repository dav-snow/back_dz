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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CharacterServiceTest {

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
    void createsCharacterWithTrimmedNameAndFullHp() {
        when(characters.save(any(Character.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Character created = service.createCharacter(actor, "  Artur  ", "WARRIOR", null);

        assertThat(created.getName()).isEqualTo("Artur");
        assertThat(created.getKind()).isEqualTo(CharacterKind.WARRIOR);
        assertThat(created.getHp()).isEqualTo(120);
        assertThat(created.getLevel()).isEqualTo(1);
        assertThat(created.getOwner()).isSameAs(actor);
    }

    @Test
    void createsCharacterWithExplicitLevel() {
        when(characters.save(any(Character.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Character created = service.createCharacter(actor, "Artur", "WARRIOR", 7);

        assertThat(created.getLevel()).isEqualTo(7);
    }

    @Test
    void rejectsLevelOutOfRange() {
        assertThatThrownBy(() -> service.createCharacter(actor, "Artur", "WARRIOR", 0))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("level должен быть от 1 до 100");
        assertThatThrownBy(() -> service.createCharacter(actor, "Artur", "WARRIOR", 101))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("level должен быть от 1 до 100");
    }

    @Test
    void rejectsBlankName() {
        assertThatThrownBy(() -> service.createCharacter(actor, "   ", "WARRIOR", null))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("name");
    }

    @Test
    void rejectsUnknownKind() {
        assertThatThrownBy(() -> service.createCharacter(actor, "Artur", "ROBOT", null))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("Неизвестный класс");
    }

    @Test
    void updatesName() {
        Character character = new Character("Artur", CharacterKind.WARRIOR, actor);
        when(characters.findByIdForUpdate(character.getId())).thenReturn(Optional.of(character));

        Character updated = service.updateCharacter(
                actor, character.getId().toString(), "Artur the Great", "WARRIOR", null);

        assertThat(updated.getName()).isEqualTo("Artur the Great");
    }

    @Test
    void updatesLevelAndKeepsItWhenFieldOmitted() {
        Character character = new Character("Artur", CharacterKind.WARRIOR, actor);
        when(characters.findByIdForUpdate(character.getId())).thenReturn(Optional.of(character));

        service.updateCharacter(actor, character.getId().toString(), "Artur", "WARRIOR", 42);
        assertThat(character.getLevel()).isEqualTo(42);

        service.updateCharacter(actor, character.getId().toString(), "Artur II", "WARRIOR", null);
        assertThat(character.getLevel()).isEqualTo(42);
    }

    @Test
    void rejectsInvalidLevelOnUpdate() {
        Character character = new Character("Artur", CharacterKind.WARRIOR, actor);
        when(characters.findByIdForUpdate(character.getId())).thenReturn(Optional.of(character));

        assertThatThrownBy(() -> service.updateCharacter(
                actor, character.getId().toString(), "Artur", "WARRIOR", 101))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("level должен быть от 1 до 100");
        assertThat(character.getLevel()).isEqualTo(1);
    }

    @Test
    void rejectsClassChangeWhenEquippedItemBecomesIncompatible() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        sword.equipTo(warrior);
        warrior.getItems().add(sword);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));

        assertThatThrownBy(() ->
                service.updateCharacter(actor, warrior.getId().toString(), "Artur", "MAGE", null))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не может использовать");
        assertThat(warrior.getKind()).isEqualTo(CharacterKind.WARRIOR);
    }

    @Test
    void deletesCharacterAndReleasesItems() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        GameItem sword = new GameItem("Sword", ItemKind.SWORD, ItemRarity.COMMON, 10, actor);
        sword.equipTo(warrior);
        warrior.getItems().add(sword);
        when(characters.findByIdForUpdate(warrior.getId())).thenReturn(Optional.of(warrior));

        service.deleteCharacter(actor, warrior.getId().toString());

        assertThat(sword.getWearer()).isNull();
        verify(characters).delete(warrior);
    }

    @Test
    void listsOwnCharactersFilteredByKind() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        when(characters.findByOwner_IdAndKind(actor.getId(), CharacterKind.WARRIOR)).thenReturn(List.of(warrior));

        List<Character> result = service.listCharacters(actor, "warrior");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getKind()).isEqualTo(CharacterKind.WARRIOR);
    }

    @Test
    void listsOwnCharactersWithoutFilter() {
        Character warrior = new Character("Artur", CharacterKind.WARRIOR, actor);
        when(characters.findByOwner_Id(actor.getId())).thenReturn(List.of(warrior));

        List<Character> result = service.listCharacters(actor, null);

        assertThat(result).containsExactly(warrior);
    }

    @Test
    void adminListsAllCharacters() {
        AppUser admin = new AppUser("root", "hash", Role.ADMIN);
        when(characters.findAll()).thenReturn(List.of());

        service.listCharacters(admin, null);

        verify(characters).findAll();
    }

    @Test
    void rejectsUnknownFilterKind() {
        assertThatThrownBy(() -> service.listCharacters(actor, "ROBOT"))
                .isInstanceOf(GameException.class);
    }
}
