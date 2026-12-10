package app.web.dto;

import app.domain.Character;
import app.domain.GameItem;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ответ по персонажу. Формат повторяет ДЗ-2 (id, name, kind, hp, maxHp,
 * equipped), но добавлены level и карта надетых предметов, собранная из связи
 * с GameItem.
 */
public record CharacterResponse(
        String id,
        String name,
        String kind,
        int hp,
        int maxHp,
        int level,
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
                equipped);
    }
}
