package app.repository;

import app.domain.Character;
import app.domain.CharacterKind;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data сам генерирует реализацию. @EntityGraph подгружает надетые
 * предметы и владельца тем же запросом — это важно для списков (без N+1) и для
 * сборки DTO уже после закрытия транзакции.
 */
public interface CharacterRepository extends JpaRepository<Character, UUID> {

    @Override
    @EntityGraph(attributePaths = {"items", "owner"})
    Optional<Character> findById(UUID id);

    @Override
    @EntityGraph(attributePaths = {"items", "owner"})
    List<Character> findAll();

    @EntityGraph(attributePaths = {"items", "owner"})
    List<Character> findByKind(CharacterKind kind);

    @EntityGraph(attributePaths = {"items", "owner"})
    List<Character> findByOwner_Id(UUID ownerId);

    @EntityGraph(attributePaths = {"items", "owner"})
    List<Character> findByOwner_IdAndKind(UUID ownerId, CharacterKind kind);

    /**
     * Блокирует строку персонажа до конца транзакции (SELECT ... FOR UPDATE).
     * Нужно там, где решение зависит от класса и экипировки одновременно:
     * иначе одновременные «сменить класс» и «надеть предмет» могут прочитать
     * одно и то же состояние и оба записать несовместимый результат.
     * Предметы намеренно не подгружаются join fetch'ем: FOR UPDATE с outer join
     * по коллекции PostgreSQL не поддерживает, их догрузит обычный запрос.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Character c where c.id = :id")
    Optional<Character> findByIdForUpdate(@Param("id") UUID id);
}
