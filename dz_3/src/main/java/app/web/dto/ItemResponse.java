package app.web.dto;

import app.domain.Character;
import app.domain.GameItem;

/**
 * Ответ по предмету. Поля ДЗ-2 (equippedBy) сохранены, справочная информация о
 * владельце добавлена рядом.
 */
public record ItemResponse(
        String id,
        String name,
        String kind,
        String rarity,
        int power,
        String equippedBy,
        String equippedSlot,
        String ownerName) {

    public static ItemResponse of(GameItem item) {
        Character owner = item.getOwner();
        return new ItemResponse(
                item.getId().toString(),
                item.getName(),
                item.getKind().name(),
                item.getRarity().name(),
                item.getPower(),
                owner == null ? null : owner.getId().toString(),
                item.getEquippedSlot() == null ? null : item.getEquippedSlot().name(),
                owner == null ? null : owner.getName());
    }
}
