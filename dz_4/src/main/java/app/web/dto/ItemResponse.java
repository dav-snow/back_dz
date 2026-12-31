package app.web.dto;

import app.domain.Character;
import app.domain.GameItem;

/**
 * Ответ по предмету. Поля ДЗ-2/ДЗ-3 сохранены (equippedBy/ownerName — это
 * персонаж, на котором надет предмет), добавлен ownerUsername — логин
 * пользователя, которому предмет принадлежит.
 */
public record ItemResponse(
        String id,
        String name,
        String kind,
        String rarity,
        int power,
        String equippedBy,
        String equippedSlot,
        String ownerName,
        String ownerUsername) {

    public static ItemResponse of(GameItem item) {
        Character wearer = item.getWearer();
        return new ItemResponse(
                item.getId().toString(),
                item.getName(),
                item.getKind().name(),
                item.getRarity().name(),
                item.getPower(),
                wearer == null ? null : wearer.getId().toString(),
                item.getEquippedSlot() == null ? null : item.getEquippedSlot().name(),
                wearer == null ? null : wearer.getName(),
                item.getOwner().getUsername());
    }
}
