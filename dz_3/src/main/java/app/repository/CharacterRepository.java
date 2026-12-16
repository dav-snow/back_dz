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
 * предметы тем же запросом — это важно для списков (пункт 5 ТЗ, без N+1).
 */
public interface CharacterRepository extends JpaRepository<Character, UUID> {

    @Override
    @EntityGraph(attributePaths = "items")
    Optional<Character> findById(UUID id);

    @Override
    @EntityGraph(attributePaths = "items")
    List<Character> findAll();

    @EntityGraph(attributePaths = "items")
    List<Character> findByKind(CharacterKind kind);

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
