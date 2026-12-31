package app.web.dto;

import app.domain.Character;
import app.domain.GameItem;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ответ по персонажу. Формат ДЗ-2/ДЗ-3 сохранён (id, name, kind, hp, maxHp,
 * level, equipped), добавлен ownerUsername — логин пользователя-владельца.
 */
public record CharacterResponse(
        String id,
        String name,
        String kind,
        int hp,
        int maxHp,
        int level,
        String ownerUsername,
        Map<String, String> equipped) {

    public static CharacterResponse of(Character character) {
        Map<String, String> equipped = new LinkedHashMap<>();
        for (GameItem item : character.getItems()) {
            equipped.put(item.getEquippedSlot().name(), item.getId().toString());
        }
        return new CharacterResponse(
                character.getId().toString(),
                character.getName(),
                character.getKind().name(),
                character.getHp(),
                character.getMaxHp(),
                character.getLevel(),
                character.getOwner().getUsername(),
                equipped);
    }
}
