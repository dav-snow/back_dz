package app.web.dto;

import app.domain.Character;
import app.domain.GameItem;

/**
 * Предмет вместе с объектом персонажа-носителя — подробный вариант списка
 * (GET /items?withOwner=true). ownerUsername — логин пользователя-владельца
 * предмета, вложенный owner — персонаж, который его носит.
 */
public record ItemWithOwnerResponse(
        String id,
        String name,
        String kind,
        String rarity,
        int power,
        String equippedSlot,
        OwnerView owner,
        String ownerUsername) {

    public record OwnerView(String id, String name, String kind) {
    }

    public static ItemWithOwnerResponse of(GameItem item) {
        Character wearer = item.getWearer();
        return new ItemWithOwnerResponse(
                item.getId().toString(),
                item.getName(),
                item.getKind().name(),
                item.getRarity().name(),
                item.getPower(),
                item.getEquippedSlot() == null ? null : item.getEquippedSlot().name(),
                wearer == null ? null : new OwnerView(wearer.getId().toString(), wearer.getName(), wearer.getKind().name()),
                item.getOwner().getUsername());
    }
}
