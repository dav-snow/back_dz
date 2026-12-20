package app.repository;

import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Фильтры из GET /items. Пустое значение параметра означает «без фильтра».
 * ownerId != null ограничивает выборку предметами одного пользователя;
 * для администратора передаётся null — он видит все предметы.
 */
public final class GameItemSpecifications {

    private GameItemSpecifications() {
    }

    public static Specification<GameItem> filter(ItemKind kind, ItemRarity rarity, Boolean free, UUID ownerId) {
        return (root, query, criteria) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (ownerId != null) {
                predicates.add(criteria.equal(root.get("owner").get("id"), ownerId));
            }
            if (kind != null) {
                predicates.add(criteria.equal(root.get("kind"), kind));
            }
            if (rarity != null) {
                predicates.add(criteria.equal(root.get("rarity"), rarity));
            }
            if (free != null) {
                // «Свободен» значит «не надет ни на одного персонажа»: это поле
                // wearer, а не пользователь-владелец owner.
                predicates.add(free
                        ? criteria.isNull(root.get("wearer"))
                        : criteria.isNotNull(root.get("wearer")));
            }
            return criteria.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }
}
