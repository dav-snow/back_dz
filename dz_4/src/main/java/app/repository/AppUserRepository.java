package app.repository;

import app.domain.AppUser;
import app.domain.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Учётные записи. Логин ищется без учёта регистра — так же, как его
 * проверяет уникальный индекс по lower(username).
 */
public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCase(String username);

    List<AppUser> findAllByOrderByUsernameAsc();

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select u from AppUser u where u.id = :id and u.enabled = true and u.role = :role")
    Optional<AppUser> findActiveForShare(@Param("id") UUID id, @Param("role") Role role);

    // Встречные запросы должны захватывать обе строки в одном порядке.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.id in (:actorId, :targetId) order by u.id")
    List<AppUser> lockActorAndTarget(@Param("actorId") UUID actorId, @Param("targetId") UUID targetId);
}
