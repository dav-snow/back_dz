package app.service;

import app.domain.Character;
import app.domain.CharacterKind;
import app.domain.GameException;
import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import app.domain.Slot;
import app.repository.CharacterRepository;
import app.repository.ItemRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Предметная логика сервиса. Про HTTP ничего не знает,
 * зависимости (хранилища) приходят через конструктор — это и есть DI.
 *
 * Методы, меняющие состояние, синхронизированы: сервис — синглтон,
 * а Tomcat дергает его из нескольких потоков.
 */
@Service
public class GameService {

    private final CharacterRepository characters;
    private final ItemRepository items;

    public GameService(CharacterRepository characters, ItemRepository items) {
        this.characters = characters;
        this.items = items;
    }

    // ---------------------------------------------------------------- персонажи

    public List<Character> listCharacters(String kindValue) {
        CharacterKind kind = parseCharacterKindOrNull(kindValue);
        List<Character> result = new ArrayList<>();
        for (Character character : characters.findAll()) {
            if (kind == null || character.getKind() == kind) {
                result.add(character);
            }
        }
        return result;
    }

    public Character getCharacter(String id) {
        return characters.findById(id)
                .orElseThrow(() -> GameException.notFound("Персонаж не найден: " + id));
    }

    public synchronized Character createCharacter(String name, String kindValue) {
        String checkedName = checkName(name, "name");
        CharacterKind kind = parseCharacterKind(kindValue);
        Character character = new Character(UUID.randomUUID().toString(), checkedName, kind);
        characters.save(character);
        return character;
    }

    public synchronized Character updateCharacter(String id, String name, String kindValue) {
        Character character = getCharacter(id);
        String checkedName = checkName(name, "name");
        CharacterKind newKind = parseCharacterKind(kindValue);

        if (newKind != character.getKind()) {
            for (String itemId : character.getEquipped().values()) {
                GameItem item = items.findById(itemId).orElse(null);
                if (item != null && !newKind.canUse(item.getKind())) {
                    throw GameException.conflict("Класс " + newKind + " не может использовать предмет " + item.getName());
                }
            }
            character.setKind(newKind);
        }
        character.setName(checkedName);
        return character;
    }

    public synchronized void deleteCharacter(String id) {
        Character character = getCharacter(id);
        for (String itemId : character.getEquipped().values()) {
            items.findById(itemId).ifPresent(GameItem::unequip);
        }
        characters.deleteById(id);
    }

    // ------------------------------------------------------- предметные операции

    public synchronized Character equip(String characterId, String itemId) {
        if (itemId == null || itemId.isBlank()) {
            throw GameException.badRequest("Поле itemId обязательно");
        }
        Character character = getCharacter(characterId);
        GameItem item = getItem(itemId);

        if (item.getEquippedBy() != null) {
            throw GameException.conflict("Предмет уже экипирован другим персонажем");
        }
        if (item.getKind().getSlot() == null) {
            throw GameException.conflict("Зелья нельзя экипировать");
        }
        if (!character.getKind().canUse(item.getKind())) {
            throw GameException.conflict("Класс " + character.getKind() + " не может использовать " + item.getKind());
        }
        Slot slot = item.getKind().getSlot();
        if (character.getEquipped().containsKey(slot)) {
            throw GameException.conflict("Слот " + slot.getWireName() + " уже занят");
        }

        character.equip(slot, item.getId());
        item.equipTo(character.getId());
        return character;
    }

    public synchronized Character unequip(String characterId, String slotValue) {
        Character character = getCharacter(characterId);
        Slot slot = Slot.byName(slotValue);
        if (slot == null) {
            throw GameException.badRequest("Неизвестный слот: " + slotValue);
        }

        String itemId = character.unequip(slot);
        if (itemId == null) {
            throw GameException.conflict("Слот " + slot.getWireName() + " пуст");
        }
        items.findById(itemId).ifPresent(GameItem::unequip);
        return character;
    }

    public synchronized Character damage(String characterId, Integer amount) {
        Character character = getCharacter(characterId);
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
        return character;
    }

    public synchronized Character useItem(String characterId, String itemId) {
        if (itemId == null || itemId.isBlank()) {
            throw GameException.badRequest("Поле itemId обязательно");
        }
        Character character = getCharacter(characterId);
        GameItem item = getItem(itemId);

        if (item.getKind() != ItemKind.POTION) {
            throw GameException.conflict("Это не зелье");
        }
        if (character.getHp() >= character.getMaxHp()) {
            throw GameException.conflict("Здоровье уже полное");
        }

        character.heal(item.getPower());
        items.deleteById(item.getId());
        return character;
    }

    // ------------------------------------------------------------------ предметы

    public List<GameItem> listItems(String kindValue, String rarityValue, Boolean free) {
        ItemKind kind = parseItemKindOrNull(kindValue);
        ItemRarity rarity = parseRarityOrNull(rarityValue);
        List<GameItem> result = new ArrayList<>();
        for (GameItem item : items.findAll()) {
            if (kind != null && item.getKind() != kind) {
                continue;
            }
            if (rarity != null && item.getRarity() != rarity) {
                continue;
            }
            boolean isFree = item.getEquippedBy() == null;
            if (free != null && free.booleanValue() != isFree) {
                continue;
            }
            result.add(item);
        }
        return result;
    }

    public GameItem getItem(String id) {
        return items.findById(id)
                .orElseThrow(() -> GameException.notFound("Предмет не найден: " + id));
    }

    public synchronized GameItem createItem(String name, String kindValue, String rarityValue, Integer power) {
        String checkedName = checkName(name, "name");
        ItemKind kind = parseItemKind(kindValue);
        ItemRarity rarity = parseRarity(rarityValue);
        int checkedPower = checkPower(power);
        GameItem item = new GameItem(UUID.randomUUID().toString(), checkedName, kind, rarity, checkedPower);
        items.save(item);
        return item;
    }

    public synchronized GameItem updateItem(String id, String name, String kindValue, String rarityValue, Integer power) {
        GameItem item = getItem(id);
        String checkedName = checkName(name, "name");
        ItemRarity rarity = parseRarity(rarityValue);
        int checkedPower = checkPower(power);

        if (kindValue != null && !kindValue.isBlank() && parseItemKind(kindValue) != item.getKind()) {
            throw GameException.badRequest("Тип предмета менять нельзя");
        }

        item.setName(checkedName);
        item.setRarity(rarity);
        item.setPower(checkedPower);
        return item;
    }

    public synchronized void deleteItem(String id) {
        GameItem item = getItem(id);
        if (item.getEquippedBy() != null) {
            throw GameException.conflict("Нельзя удалить экипированный предмет");
        }
        items.deleteById(id);
    }

    // ----------------------------------------------------------------- проверки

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
        return power.intValue();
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
            throw GameException.badRequest("Поле kind обязательно (SWORD, STAFF, PLATE, ROBE или POTION)");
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
