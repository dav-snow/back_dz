package app.web.dto;

import app.domain.Character;
import app.domain.GameItem;

/**
 * Предмет вместе с объектом владельца — подробный вариант списка
 * (GET /items?withOwner=true).
 */
public record ItemWithOwnerResponse(
        String id,
        String name,
        String kind,
        String rarity,
        int power,
        String equippedSlot,
        OwnerView owner) {

    public record OwnerView(String id, String name, String kind) {
    }

    public static ItemWithOwnerResponse of(GameItem item) {
        Character owner = item.getOwner();
        return new ItemWithOwnerResponse(
                item.getId().toString(),
                item.getName(),
                item.getKind().name(),
                item.getRarity().name(),
                item.getPower(),
                item.getEquippedSlot() == null ? null : item.getEquippedSlot().name(),
                owner == null ? null : new OwnerView(owner.getId().toString(), owner.getName(), owner.getKind().name()));
    }
}
