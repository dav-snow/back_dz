package app.web.dto;

import app.domain.Character;
import app.domain.GameItem;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Персонаж вместе с деталями надетых предметов — подробный вариант списка
 * (GET /characters?withItems=true).
 */
public record CharacterDetailsResponse(
        String id,
        String name,
        String kind,
        int hp,
        int maxHp,
        int level,
        String ownerUsername,
        Map<String, String> equipped,
        List<EquippedItemView> items) {

    public record EquippedItemView(
            String id,
            String name,
            String kind,
            String rarity,
            int power,
            String slot) {
    }

    public static CharacterDetailsResponse of(Character character) {
        Map<String, String> equipped = new LinkedHashMap<>();
        List<EquippedItemView> items = character.getItems().stream()
                .map(item -> new EquippedItemView(
                        item.getId().toString(),
                        item.getName(),
                        item.getKind().name(),
                        item.getRarity().name(),
                        item.getPower(),
                        item.getEquippedSlot().name()))
                .toList();
        for (GameItem item : character.getItems()) {
            equipped.put(item.getEquippedSlot().name(), item.getId().toString());
        }
        return new CharacterDetailsResponse(
                character.getId().toString(),
                character.getName(),
                character.getKind().name(),
                character.getHp(),
                character.getMaxHp(),
                character.getLevel(),
                character.getOwner().getUsername(),
                equipped,
                items);
    }
}
