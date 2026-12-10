package app.repository;

import app.domain.GameItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Фильтры списка предметов описаны в {@link GameItemSpecifications}, чтобы не
 * плодить комбинации производных методов вида findByKindAndRarityAndOwnerIsNull.
 */
public interface GameItemRepository extends JpaRepository<GameItem, UUID>, JpaSpecificationExecutor<GameItem> {

    @Override
    @EntityGraph(attributePaths = "owner")
    Optional<GameItem> findById(UUID id);

    @Override
    @EntityGraph(attributePaths = "owner")
    List<GameItem> findAll();

    @Override
    @EntityGraph(attributePaths = "owner")
    List<GameItem> findAll(org.springframework.data.jpa.domain.Specification<GameItem> spec);
}
