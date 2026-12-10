package app.service;

import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import app.domain.Slot;
import app.repository.CharacterRepository;
import app.repository.GameItemRepository;
import app.repository.GameItemSpecifications;
import app.web.dto.CharacterResponse;
import app.web.dto.ItemResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Вся предметная логика. Ничего про HTTP не знает: репозитории приходят в
 * конструктор, а транзакциями управляет Spring. Возвращаются сразу DTO, потому
 * что при open-in-view=false ленивые связи нельзя дочитывать в контроллере.
 */
@Service
public class GameService {

    private final CharacterRepository characters;
    private final GameItemRepository items;

    public GameService(CharacterRepository characters, GameItemRepository items) {
        this.characters = characters;
        this.items = items;
    }

    // ------------------------------------------------------------------ чтение

    @Transactional(readOnly = true)
    public List<CharacterResponse> listCharacters(String kindValue) {
        CharacterKind kind = parseCharacterKindOrNull(kindValue);
        List<Character> found = kind == null ? characters.findAll() : characters.findByKind(kind);
        return found.stream().map(CharacterResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public CharacterResponse getCharacter(String id) {
        return CharacterResponse.of(findCharacter(id));
    }

    @Transactional(readOnly = true)
    public List<ItemResponse> listItems(String kindValue, String rarityValue, Boolean free) {
        ItemKind kind = parseItemKindOrNull(kindValue);
        ItemRarity rarity = parseRarityOrNull(rarityValue);
        return items.findAll(GameItemSpecifications.filter(kind, rarity, free))
                .stream()
                .map(ItemResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public ItemResponse getItem(String id) {
        return ItemResponse.of(findItem(id));
    }

    // ------------------------------------------------------ изменение персонажей

    @Transactional
    public CharacterResponse createCharacter(String name, String kindValue) {
        String checkedName = checkName(name, "name");
        CharacterKind kind = parseCharacterKind(kindValue);
        Character character = characters.save(new Character(checkedName, kind));
        return CharacterResponse.of(character);
    }

    @Transactional
    public CharacterResponse updateCharacter(String id, String name, String kindValue) {
        Character character = findCharacter(id);
        String checkedName = checkName(name, "name");
        CharacterKind newKind = parseCharacterKind(kindValue);

        if (newKind != character.getKind()) {
            for (GameItem item : character.getItems()) {
                if (!newKind.canUse(item.getKind())) {
                    throw GameException.conflict(
                            "Класс " + newKind + " не может использовать предмет " + item.getName());
                }
            }
            character.setKind(newKind);
        }
        character.setName(checkedName);
        return CharacterResponse.of(character);
    }

    @Transactional
    public void deleteCharacter(String id) {
        Character character = findCharacter(id);
        // Снимаем вещи перед удалением: так они гарантированно освобождаются, а
        // внешний ключ ON DELETE SET NULL остаётся страховкой на уровне схемы.
        for (GameItem item : character.getItems()) {
            item.unequip();
        }
        characters.delete(character);
    }

    // ------------------------------------------------------- предметные операции

    @Transactional
    public CharacterResponse equip(String characterId, String itemId) {
        Character character = findCharacter(characterId);
        GameItem item = findItem(bodyItemId(itemId));

        if (!item.isFree()) {
            throw GameException.conflict("Предмет уже экипирован другим персонажем");
        }
        Slot slot = item.getKind().getSlot();
        if (slot == null) {
            throw GameException.conflict("Зелья нельзя экипировать");
        }
        if (!character.getKind().canUse(item.getKind())) {
            throw GameException.conflict(
                    "Класс " + character.getKind() + " не может использовать " + item.getKind());
        }
        if (character.equippedIn(slot).isPresent()) {
            throw GameException.conflict("Слот " + slot.getWireName() + " уже занят");
        }

        item.equipTo(character, slot);
        character.getItems().add(item);
        return CharacterResponse.of(character);
    }

    @Transactional
    public CharacterResponse unequip(String characterId, String slotValue) {
        Character character = findCharacter(characterId);
        Slot slot = Slot.byName(slotValue);
        if (slot == null) {
            throw GameException.badRequest("Неизвестный слот: " + slotValue);
        }

        GameItem item = character.equippedIn(slot)
                .orElseThrow(() -> GameException.conflict("Слот " + slot.getWireName() + " пуст"));
        item.unequip();
        character.getItems().remove(item);
        return CharacterResponse.of(character);
    }

    @Transactional
    public CharacterResponse damage(String characterId, Integer amount) {
        Character character = findCharacter(characterId);
        if (amount == null) {
            throw GameException.badRequest("Поле amount обязательно");
        }
        if (amount < 1 || amount > 1000) {
            throw GameException.badRequest("amount должен быть от 1 до 1000");
        }
        if (character.getHp() == 0) {
            throw GameException.conflict("Персонаж уже повержен");
        }
        character.takeDamage(amount);
        return CharacterResponse.of(character);
    }

    @Transactional
    public CharacterResponse useItem(String characterId, String itemId) {
        Character character = findCharacter(characterId);
        GameItem item = findItem(bodyItemId(itemId));

        if (item.getKind() != ItemKind.POTION) {
            throw GameException.conflict("Это не зелье");
        }
        if (character.getHp() == 0) {
            throw GameException.conflict("Персонаж повержен, зелье уже не поможет");
        }
        if (character.getHp() >= character.getMaxHp()) {
            throw GameException.conflict("Здоровье уже полное");
        }

        character.heal(item.getPower());
        items.delete(item);
        return CharacterResponse.of(character);
    }

    // ---------------------------------------------------------- изменение вещей

    @Transactional
    public ItemResponse createItem(String name, String kindValue, String rarityValue, Integer power) {
        String checkedName = checkName(name, "name");
        ItemKind kind = parseItemKind(kindValue);
        ItemRarity rarity = parseRarity(rarityValue);
        int checkedPower = checkPower(power);
        GameItem item = items.save(new GameItem(checkedName, kind, rarity, checkedPower));
        return ItemResponse.of(item);
    }

    @Transactional
    public ItemResponse updateItem(String id, String name, String kindValue, String rarityValue, Integer power) {
        GameItem item = findItem(id);
        String checkedName = checkName(name, "name");
        ItemRarity rarity = parseRarity(rarityValue);
        int checkedPower = checkPower(power);

        // Тип менять нельзя: от него зависят слот и совместимость с классом.
        if (kindValue != null && !kindValue.isBlank() && parseItemKind(kindValue) != item.getKind()) {
            throw GameException.badRequest("Тип предмета менять нельзя");
        }

        item.setName(checkedName);
        item.setRarity(rarity);
        item.setPower(checkedPower);
        return ItemResponse.of(item);
    }

    @Transactional
    public void deleteItem(String id) {
        GameItem item = findItem(id);
        if (!item.isFree()) {
            throw GameException.conflict("Нельзя удалить экипированный предмет");
        }
        items.delete(item);
    }

    // ---------------------------------------------------------------- поиск

    private Character findCharacter(String rawId) {
        UUID id = parsePathId(rawId);
        if (id == null) {
            throw GameException.notFound("Персонаж не найден: " + rawId);
        }
        return findCharacter(id, rawId);
    }

    private Character findCharacter(UUID id, String rawId) {
        return characters.findById(id)
                .orElseThrow(() -> GameException.notFound("Персонаж не найден: " + rawId));
    }

    private GameItem findItem(String rawId) {
        UUID id = parsePathId(rawId);
        if (id == null) {
            throw GameException.notFound("Предмет не найден: " + rawId);
        }
        return findItem(id, rawId);
    }

    private GameItem findItem(UUID id) {
        return findItem(id, id.toString());
    }

    private GameItem findItem(UUID id, String rawId) {
        return items.findById(id)
                .orElseThrow(() -> GameException.notFound("Предмет не найден: " + rawId));
    }

    private UUID bodyItemId(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            throw GameException.badRequest("Поле itemId обязательно");
        }
        UUID id = parsePathId(rawId);
        if (id == null) {
            throw GameException.badRequest("Некорректный itemId: " + rawId);
        }
        return id;
    }

    private UUID parsePathId(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(rawId.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ------------------------------------------------------------ валидация

    private String checkName(String value, String field) {
        if (value == null || value.isBlank()) {
            throw GameException.badRequest("Поле " + field + " обязательно и не должно быть пустым");
        }
        String trimmed = value.trim();
        if (trimmed.length() > 64) {
            throw GameException.badRequest("Имя слишком длинное (максимум 64 символа)");
        }
        return trimmed;
    }

    private int checkPower(Integer power) {
        if (power == null) {
            throw GameException.badRequest("Поле power обязательно");
        }
        if (power < 1 || power > 1000) {
            throw GameException.badRequest("power должен быть от 1 до 1000");
        }
        return power;
    }

    private CharacterKind parseCharacterKindOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return CharacterKind.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("Неизвестный класс персонажа: " + value);
        }
    }

    private CharacterKind parseCharacterKind(String value) {
        CharacterKind kind = parseCharacterKindOrNull(value);
        if (kind == null) {
            throw GameException.badRequest("Поле kind обязательно (WARRIOR или MAGE)");
        }
        return kind;
    }

    private ItemKind parseItemKindOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ItemKind.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("Неизвестный тип предмета: " + value);
        }
    }

    private ItemKind parseItemKind(String value) {
        ItemKind kind = parseItemKindOrNull(value);
        if (kind == null) {
            throw GameException.badRequest(
                    "Поле kind обязательно (SWORD, STAFF, PLATE, ROBE или POTION)");
        }
        return kind;
    }

    private ItemRarity parseRarityOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ItemRarity.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("Неизвестная редкость: " + value);
        }
    }

    private ItemRarity parseRarity(String value) {
        if (value == null || value.isBlank()) {
            return ItemRarity.COMMON;
        }
        return parseRarityOrNull(value);
    }
}
