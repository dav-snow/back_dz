package app.repository;

import app.domain.GameItem;
import app.domain.ItemKind;
import app.domain.ItemRarity;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Фильтры из GET /items. Пустое значение параметра означает «без фильтра».
 */
public final class GameItemSpecifications {

    private GameItemSpecifications() {
    }

    public static Specification<GameItem> filter(ItemKind kind, ItemRarity rarity, Boolean free) {
        return (root, query, criteria) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (kind != null) {
                predicates.add(criteria.equal(root.get("kind"), kind));
            }
            if (rarity != null) {
                predicates.add(criteria.equal(root.get("rarity"), rarity));
            }
            if (free != null) {
                predicates.add(free
                        ? criteria.isNull(root.get("owner"))
                        : criteria.isNotNull(root.get("owner")));
            }
            return criteria.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }
}
