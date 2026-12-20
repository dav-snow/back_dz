package app.repository;

import app.domain.GameItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Фильтры списка предметов описаны в {@link GameItemSpecifications}, чтобы не
 * плодить комбинации производных методов вида findByKindAndRarityAndOwnerIsNull.
 */
public interface GameItemRepository extends JpaRepository<GameItem, UUID>, JpaSpecificationExecutor<GameItem> {

    @Override
    @EntityGraph(attributePaths = {"wearer", "owner"})
    Optional<GameItem> findById(UUID id);

    @Override
    @EntityGraph(attributePaths = {"wearer", "owner"})
    List<GameItem> findAll();

    @Override
    @EntityGraph(attributePaths = {"wearer", "owner"})
    List<GameItem> findAll(Specification<GameItem> spec);

    /**
     * Блокирует строку предмета до конца транзакции: одновременные экипировка,
     * передача и удаление одного и того же предмета выстраиваются в очередь.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from GameItem i where i.id = :id")
    Optional<GameItem> findByIdForUpdate(@Param("id") UUID id);
}
