package app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Хранилище данных и все правила игры. Про HTTP здесь ничего не знаем.
 */
public class GameStore {

    private final Map<String, Character> characters = new LinkedHashMap<>();
    private final Map<String, GameItem> items = new LinkedHashMap<>();

    public synchronized List<Character> getCharacters(CharacterKind kind) {
        List<Character> result = new ArrayList<>();
        for (Character character : characters.values()) {
            if (kind == null || character.getKind() == kind) {
                result.add(character);
            }
        }
        return result;
    }

    public synchronized Character getCharacter(String id) {
        Character character = characters.get(id);
        if (character == null) {
            throw GameException.notFound("Персонаж не найден: " + id);
        }
        return character;
    }

    public synchronized Character createCharacter(String name, String kindValue) {
        String checkedName = checkName(name);
        CharacterKind kind = parseCharacterKind(kindValue);
        Character character = new Character(UUID.randomUUID().toString(), checkedName, kind);
        characters.put(character.getId(), character);
        return character;
    }

    public synchronized Character updateCharacter(String id, String name, String kindValue) {
        Character character = getCharacter(id);
        String checkedName = checkName(name);
        CharacterKind newKind = parseCharacterKind(kindValue);

        if (newKind != character.getKind()) {
            for (String itemId : character.getEquipped().values()) {
                GameItem item = items.get(itemId);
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
            GameItem item = items.get(itemId);
            if (item != null) {
                item.unequip();
            }
        }
        characters.remove(id);
    }

    public synchronized List<GameItem> getItems(ItemKind kind, ItemRarity rarity, Boolean free) {
        List<GameItem> result = new ArrayList<>();
        for (GameItem item : items.values()) {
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

    public synchronized GameItem getItem(String id) {
        GameItem item = items.get(id);
        if (item == null) {
            throw GameException.notFound("Предмет не найден: " + id);
        }
        return item;
    }

    public synchronized GameItem createItem(String name, String kindValue, String rarityValue, Integer power) {
        String checkedName = checkName(name);
        ItemKind kind = parseItemKind(kindValue);
        ItemRarity rarity = parseRarity(rarityValue);
        int checkedPower = checkPower(power);
        GameItem item = new GameItem(UUID.randomUUID().toString(), checkedName, kind, rarity, checkedPower);
        items.put(item.getId(), item);
        return item;
    }

    public synchronized GameItem updateItem(String id, String name, String kindValue, String rarityValue, Integer power) {
        GameItem item = getItem(id);
        String checkedName = checkName(name);
        ItemRarity rarity = parseRarity(rarityValue);
        int checkedPower = checkPower(power);

        if (kindValue != null && !kindValue.isBlank()) {
            ItemKind newKind = parseItemKind(kindValue);
            if (newKind != item.getKind()) {
                throw GameException.badRequest("Тип предмета менять нельзя");
            }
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
        items.remove(id);
    }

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
        GameItem item = items.get(itemId);
        if (item != null) {
            item.unequip();
        }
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
        character.takeDamage(amount.intValue());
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
        items.remove(item.getId());
        return character;
    }

    private String checkName(String value) {
        if (value == null || value.isBlank()) {
            throw GameException.badRequest("Поле name обязательно и не должно быть пустым");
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

    private CharacterKind parseCharacterKind(String value) {
        if (value == null || value.isBlank()) {
            throw GameException.badRequest("Поле kind обязательно (WARRIOR или MAGE)");
        }
        try {
            return CharacterKind.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("Неизвестный класс персонажа: " + value);
        }
    }

    private ItemKind parseItemKind(String value) {
        if (value == null || value.isBlank()) {
            throw GameException.badRequest("Поле kind обязательно (SWORD, STAFF, PLATE, ROBE или POTION)");
        }
        try {
            return ItemKind.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("Неизвестный тип предмета: " + value);
        }
    }

    private ItemRarity parseRarity(String value) {
        if (value == null || value.isBlank()) {
            return ItemRarity.COMMON;
        }
        try {
            return ItemRarity.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("Неизвестная редкость: " + value);
        }
    }
}
