package app.repository;

import app.domain.Character;
import app.domain.CharacterKind;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
