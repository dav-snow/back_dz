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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Вся предметная логика. Про HTTP и DTO ничего не знает: возвращает сущности
 * домена, репозитории приходят в конструктор, транзакциями управляет Spring.
 *
 * Операции, которые меняют экипировку или класс, сначала блокируют строку
 * персонажа (SELECT ... FOR UPDATE). Оптимистичная блокировка (@Version) тут
 * не помогает: «надеть предмет» меняет строку предмета, а не персонажа, поэтому
 * одновременная смена класса не увидела бы конфликта версий и маг остался бы с
 * мечом. Пессимистичная блокировка выстраивает такие операции в очередь.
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
    public List<Character> listCharacters(String kindValue) {
        CharacterKind kind = parseCharacterKindOrNull(kindValue);
        // @EntityGraph в репозитории подгружает надетые предметы одним запросом,
        // поэтому список можно отдавать в контроллер без риска N+1.
        return kind == null ? characters.findAll() : characters.findByKind(kind);
    }

    @Transactional(readOnly = true)
    public Character getCharacter(String id) {
        return findCharacter(id);
    }

    @Transactional(readOnly = true)
    public List<GameItem> listItems(String kindValue, String rarityValue, Boolean free) {
        ItemKind kind = parseItemKindOrNull(kindValue);
        ItemRarity rarity = parseRarityOrNull(rarityValue);
        // Владельцы подгружаются @EntityGraph'ом в репозитории.
        return items.findAll(GameItemSpecifications.filter(kind, rarity, free));
    }

    @Transactional(readOnly = true)
    public GameItem getItem(String id) {
        return findItem(id);
    }

    // ------------------------------------------------------ изменение персонажей

    @Transactional
    public Character createCharacter(String name, String kindValue, Integer level) {
        String checkedName = checkName(name, "name");
        CharacterKind kind = parseCharacterKind(kindValue);
        int checkedLevel = level == null ? 1 : checkLevel(level);
        Character character = new Character(checkedName, kind);
        character.setLevel(checkedLevel);
        return characters.save(character);
    }

    @Transactional
    public Character updateCharacter(String id, String name, String kindValue, Integer level) {
        Character character = lockCharacter(id);
        initializeItems(character);
        String checkedName = checkName(name, "name");
        CharacterKind newKind = parseCharacterKind(kindValue);
        if (level != null) {
            checkLevel(level);
        }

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
        if (level != null) {
            character.setLevel(level);
        }
        return character;
    }

    @Transactional
    public void deleteCharacter(String id) {
        Character character = lockCharacter(id);
        initializeItems(character);
        // Снимаем вещи перед удалением: так они гарантированно освобождаются, а
        // внешний ключ ON DELETE SET NULL остаётся страховкой на уровне схемы.
        for (GameItem item : character.getItems()) {
            item.unequip();
        }
        characters.delete(character);
    }

    // ------------------------------------------------------- предметные операции

    @Transactional
    public Character equip(String characterId, String itemId) {
        Character character = lockCharacter(characterId);
        initializeItems(character);
        GameItem item = lockItem(bodyItemId(itemId));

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

        item.equipTo(character);
        character.getItems().add(item);
        return character;
    }

    @Transactional
    public Character unequip(String characterId, String slotValue) {
        Character character = lockCharacter(characterId);
        initializeItems(character);
        Slot slot = Slot.byName(slotValue);
        if (slot == null) {
            throw GameException.badRequest("Неизвестный слот: " + slotValue);
        }

        GameItem item = character.equippedIn(slot)
                .orElseThrow(() -> GameException.conflict("Слот " + slot.getWireName() + " пуст"));
        // Блокируем предмет после персонажа — тот же порядок, что и в equip:
        // так параллельные операции не образуют взаимную блокировку.
        lockItem(item.getId());
        item.unequip();
        character.getItems().remove(item);
        return character;
    }

    /**
     * Передача надетого предмета другому персонажу — операция сразу над двумя
     * связанными объектами в одной транзакции.
     *
     * Предмет снимается с отправителя и изменения принудительно сбрасываются в
     * базу (flush) до проверки получателя. Если проверка не проходит, исключение
     * откатывает транзакцию вместе с уже отправленным UPDATE — ни один из
     * персонажей не меняется.
     */
    @Transactional
    public TransferResult transferItem(String fromCharacterId, String itemId, String toCharacterId) {
        UUID fromId = characterId(fromCharacterId);
        UUID toId = characterId(toCharacterId);
        if (fromId.equals(toId)) {
            throw GameException.badRequest("Нельзя передать предмет самому себе");
        }

        // Блокируем обоих персонажей в порядке UUID, чтобы встречные передачи
        // A->B и B->A не заблокировали друг друга насмерть.
        UUID firstId = fromId.compareTo(toId) < 0 ? fromId : toId;
        UUID secondId = firstId.equals(fromId) ? toId : fromId;
        String firstRaw = firstId.equals(fromId) ? fromCharacterId : toCharacterId;
        String secondRaw = secondId.equals(fromId) ? fromCharacterId : toCharacterId;
        Character firstLocked = lockCharacter(firstId, firstRaw);
        Character secondLocked = lockCharacter(secondId, secondRaw);
        Character source = fromId.equals(firstId) ? firstLocked : secondLocked;
        Character target = toId.equals(firstId) ? firstLocked : secondLocked;
        initializeItems(source);
        initializeItems(target);

        GameItem item = lockItem(bodyItemId(itemId));
        if (item.getOwner() == null || !item.getOwner().getId().equals(fromId)) {
            throw GameException.conflict("Предмет не надет на этого персонажа");
        }

        Slot slot = item.getKind().getSlot();
        if (slot == null) {
            throw GameException.conflict("Зелья нельзя экипировать");
        }
        // Побочный эффект №1: персонаж-отправитель расстаётся с вещью.
        item.unequip();
        source.getItems().remove(item);
        // Реальное изменение уже ушло в базу; дальше его либо дополнит вторая
        // половина операции, либо откатит исключение.
        items.flush();

        if (!target.getKind().canUse(item.getKind())) {
            throw GameException.conflict(
                    "Класс " + target.getKind() + " не может использовать " + item.getKind());
        }
        if (target.equippedIn(slot).isPresent()) {
            throw GameException.conflict("Слот " + slot.getWireName() + " у получателя занят");
        }

        // Побочный эффект №2: вещь переходит получателю.
        item.equipTo(target);
        target.getItems().add(item);
        return new TransferResult(source, target);
    }

    @Transactional
    public Character damage(String characterId, Integer amount) {
        Character character = lockCharacter(characterId);
        initializeItems(character);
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

    @Transactional
    public Character useItem(String characterId, String itemId) {
        Character character = lockCharacter(characterId);
        initializeItems(character);
        GameItem item = lockItem(bodyItemId(itemId));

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
        return character;
    }

    // ---------------------------------------------------------- изменение вещей

    @Transactional
    public GameItem createItem(String name, String kindValue, String rarityValue, Integer power) {
        String checkedName = checkName(name, "name");
        ItemKind kind = parseItemKind(kindValue);
        ItemRarity rarity = parseRarity(rarityValue);
        int checkedPower = checkPower(power);
        return items.save(new GameItem(checkedName, kind, rarity, checkedPower));
    }

    @Transactional
    public GameItem updateItem(String id, String name, String kindValue, String rarityValue, Integer power) {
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
        return item;
    }

    @Transactional
    public void deleteItem(String id) {
        GameItem item = lockItem(id);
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

    private GameItem findItem(UUID id, String rawId) {
        return items.findById(id)
                .orElseThrow(() -> GameException.notFound("Предмет не найден: " + rawId));
    }

    private Character lockCharacter(String rawId) {
        UUID id = parsePathId(rawId);
        if (id == null) {
            throw GameException.notFound("Персонаж не найден: " + rawId);
        }
        return lockCharacter(id, rawId);
    }

    private Character lockCharacter(UUID id, String rawId) {
        return characters.findByIdForUpdate(id)
                .orElseThrow(() -> GameException.notFound("Персонаж не найден: " + rawId));
    }

    private GameItem lockItem(String rawId) {
        UUID id = parsePathId(rawId);
        if (id == null) {
            throw GameException.notFound("Предмет не найден: " + rawId);
        }
        return lockItem(id, rawId);
    }

    private GameItem lockItem(UUID id) {
        return lockItem(id, id.toString());
    }

    private GameItem lockItem(UUID id, String rawId) {
        return items.findByIdForUpdate(id)
                .orElseThrow(() -> GameException.notFound("Предмет не найден: " + rawId));
    }

    private void initializeItems(Character character) {
        // Обращение к размеру ленивой коллекции внутри транзакции загружает её,
        // чтобы контроллер мог собрать DTO уже после закрытия сессии.
        character.getItems().size();
    }

    private UUID characterId(String rawId) {
        UUID id = parsePathId(rawId);
        if (id == null) {
            throw GameException.notFound("Персонаж не найден: " + rawId);
        }
        return id;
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

    private int checkLevel(Integer level) {
        if (level < 1 || level > 100) {
            throw GameException.badRequest("level должен быть от 1 до 100");
        }
        return level;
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
