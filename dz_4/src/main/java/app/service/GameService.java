package app.service;

import app.domain.AppUser;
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
 * Доступ к ресурсам проверяется здесь по пользователю-владельцу: обычный
 * пользователь видит и меняет только свои персонажи и предметы, администратор —
 * ресурсы всех пользователей. Отказ бросается до любых изменений, поэтому
 * данные при нём остаются прежними.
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
    public List<Character> listCharacters(AppUser actor, String kindValue) {
        CharacterKind kind = parseCharacterKindOrNull(kindValue);
        // @EntityGraph в репозитории подгружает надетые предметы и владельца
        // одним запросом, поэтому список можно отдавать в контроллер без N+1.
        if (actor.isAdmin()) {
            return kind == null ? characters.findAll() : characters.findByKind(kind);
        }
        return kind == null
                ? characters.findByOwner_Id(actor.getId())
                : characters.findByOwner_IdAndKind(actor.getId(), kind);
    }

    @Transactional(readOnly = true)
    public Character getCharacter(AppUser actor, String id) {
        Character character = findCharacter(id);
        ensureAccess(actor, character.getOwner(), "персонажу");
        return character;
    }

    @Transactional(readOnly = true)
    public List<GameItem> listItems(AppUser actor, String kindValue, String rarityValue, Boolean free) {
        ItemKind kind = parseItemKindOrNull(kindValue);
        ItemRarity rarity = parseRarityOrNull(rarityValue);
        // Администратор видит все предметы (ownerId = null), обычный — только свои.
        UUID ownerId = actor.isAdmin() ? null : actor.getId();
        return items.findAll(GameItemSpecifications.filter(kind, rarity, free, ownerId));
    }

    @Transactional(readOnly = true)
    public GameItem getItem(AppUser actor, String id) {
        GameItem item = findItem(id);
        ensureAccess(actor, item.getOwner(), "предмету");
        return item;
    }

    // ------------------------------------------------------ изменение персонажей

    @Transactional
    public Character createCharacter(AppUser actor, String name, String kindValue, Integer level) {
        String checkedName = checkName(name, "name");
        CharacterKind kind = parseCharacterKind(kindValue);
        int checkedLevel = level == null ? 1 : checkLevel(level);
        Character character = new Character(checkedName, kind, actor);
        character.setLevel(checkedLevel);
        Character saved = characters.save(character);
        // Владелец мог прийти отсоединённой сущностью из Security-контекста;
        // обращаемся к нему внутри транзакции, чтобы DTO собралось без сессии.
        saved.getOwner().getUsername();
        return saved;
    }

    @Transactional
    public Character updateCharacter(AppUser actor, String id, String name, String kindValue, Integer level) {
        Character character = lockCharacter(id);
        ensureAccess(actor, character.getOwner(), "персонажу");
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
    public void deleteCharacter(AppUser actor, String id) {
        Character character = lockCharacter(id);
        ensureAccess(actor, character.getOwner(), "персонажу");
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
    public Character equip(AppUser actor, String characterId, String itemId) {
        Character character = lockCharacter(characterId);
        ensureAccess(actor, character.getOwner(), "персонажу");
        initializeItems(character);
        GameItem item = lockItem(bodyItemId(itemId));
        ensureAccess(actor, item.getOwner(), "предмету");
        ensureSameOwner(character, item);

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
    public Character unequip(AppUser actor, String characterId, String slotValue) {
        Character character = lockCharacter(characterId);
        ensureAccess(actor, character.getOwner(), "персонажу");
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
     * Обычный пользователь передаёт предмет только между своими персонажами.
     * Администратор может передать предмет персонажу другого пользователя: тогда
     * предмет вместе с экипировкой переходит новому владельцу (assigned owner
     * меняется на владельца получателя), иначе один пользователь получил бы
     * доступ к чужому инвентарю.
     *
     * Предмет снимается с отправителя и изменения принудительно сбрасываются в
     * базу (flush) до проверки получателя. Если проверка не проходит, исключение
     * откатывает транзакцию вместе с уже отправленным UPDATE — ни один из
     * персонажей не меняется.
     */
    @Transactional
    public TransferResult transferItem(AppUser actor, String fromCharacterId, String itemId, String toCharacterId) {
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
        ensureAccess(actor, source.getOwner(), "персонажу");
        ensureAccess(actor, target.getOwner(), "персонажу");
        initializeItems(source);
        initializeItems(target);

        GameItem item = lockItem(bodyItemId(itemId));
        ensureAccess(actor, item.getOwner(), "предмету");
        if (item.getWearer() == null || !item.getWearer().getId().equals(fromId)) {
            throw GameException.conflict("Предмет не надет на этого персонажа");
        }
        if (!item.getOwner().getId().equals(source.getOwner().getId())) {
            throw GameException.conflict("Предмет принадлежит другому пользователю");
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

        // Побочный эффект №2: вещь переходит получателю. Если получатель —
        // персонаж другого пользователя (так может только администратор),
        // предмет переходит новому владельцу вместе с экипировкой.
        if (!item.getOwner().getId().equals(target.getOwner().getId())) {
            item.assignOwner(target.getOwner());
        }
        item.equipTo(target);
        target.getItems().add(item);
        return new TransferResult(source, target);
    }

    @Transactional
    public Character damage(AppUser actor, String characterId, Integer amount) {
        Character character = lockCharacter(characterId);
        ensureAccess(actor, character.getOwner(), "персонажу");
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
    public Character useItem(AppUser actor, String characterId, String itemId) {
        Character character = lockCharacter(characterId);
        ensureAccess(actor, character.getOwner(), "персонажу");
        initializeItems(character);
        GameItem item = lockItem(bodyItemId(itemId));
        ensureAccess(actor, item.getOwner(), "предмету");
        ensureSameOwner(character, item);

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
    public GameItem createItem(AppUser actor, String name, String kindValue, String rarityValue, Integer power) {
        String checkedName = checkName(name, "name");
        ItemKind kind = parseItemKind(kindValue);
        ItemRarity rarity = parseRarity(rarityValue);
        int checkedPower = checkPower(power);
        GameItem saved = items.save(new GameItem(checkedName, kind, rarity, checkedPower, actor));
        saved.getOwner().getUsername();
        return saved;
    }

    @Transactional
    public GameItem updateItem(AppUser actor, String id, String name, String kindValue,
                               String rarityValue, Integer power) {
        GameItem item = findItem(id);
        ensureAccess(actor, item.getOwner(), "предмету");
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
    public void deleteItem(AppUser actor, String id) {
        GameItem item = lockItem(id);
        ensureAccess(actor, item.getOwner(), "предмету");
        if (!item.isFree()) {
            throw GameException.conflict("Нельзя удалить экипированный предмет");
        }
        items.delete(item);
    }

    // ---------------------------------------------------------------- доступ

    /**
     * Доступ к ресурсу: владелец или администратор. Обращение к
     * owner.getUsername() заодно инициализирует ленивого владельца, пока
     * транзакция ещё открыта, — потом контроллер соберёт DTO без запросов.
     */
    private void ensureAccess(AppUser actor, AppUser owner, String resource) {
        if (actor == null) {
            throw GameException.forbidden("Требуется аутентификация");
        }
        if (owner == null) {
            throw GameException.forbidden("Нет доступа к чужому " + resource);
        }
        owner.getUsername();
        if (!actor.isAdmin() && !actor.getId().equals(owner.getId())) {
            throw GameException.forbidden("Нет доступа к чужому " + resource);
        }
    }

    private void ensureSameOwner(Character character, GameItem item) {
        if (!character.getOwner().getId().equals(item.getOwner().getId())) {
            throw GameException.conflict("Предмет и персонаж принадлежат разным пользователям");
        }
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
