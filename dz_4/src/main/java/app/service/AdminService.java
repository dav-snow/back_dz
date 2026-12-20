package app.service;

import app.domain.AppUser;
import app.domain.GameException;
import app.domain.Role;
import app.repository.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Операции администратора: список пользователей, смена роли, блокировка и
 * удаление учётной записи. Права проверяются здесь ещё раз, независимо от
 * Spring Security, — так правило покрывается обычным юнит-тестом без контекста.
 */
@Service
public class AdminService {

    private final AppUserRepository users;

    public AdminService(AppUserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<AppUser> listUsers(AppUser actor) {
        requireAdmin(actor);
        return users.findAllByOrderByUsernameAsc();
    }

    @Transactional(readOnly = true)
    public AppUser getUser(AppUser actor, String rawId) {
        requireAdmin(actor);
        return findUser(rawId);
    }

    @Transactional
    public AppUser updateUser(AppUser actor, String rawId, Role role, Boolean enabled) {
        requireAdmin(actor);
        if (role == null && enabled == null) {
            throw GameException.badRequest("Нужно указать role и/или enabled");
        }
        AppUser target = lockUser(rawId);
        if (target.getId().equals(actor.getId())) {
            throw GameException.conflict("Нельзя менять роль или блокировать собственную учётную запись");
        }
        if (role != null) {
            target.setRole(role);
        }
        if (enabled != null) {
            target.setEnabled(enabled);
        }
        return target;
    }

    /**
     * Удаление учётной записи. Персонажи и предметы пользователя удаляются
     * каскадом внешних ключей (ON DELETE CASCADE), поэтому чужого «сиротства»
     * в базе не остаётся.
     */
    @Transactional
    public void deleteUser(AppUser actor, String rawId) {
        requireAdmin(actor);
        AppUser target = lockUser(rawId);
        if (target.getId().equals(actor.getId())) {
            throw GameException.conflict("Нельзя удалить собственную учётную запись");
        }
        users.delete(target);
    }

    private void requireAdmin(AppUser actor) {
        if (actor == null || !actor.isAdmin()) {
            throw GameException.forbidden("Требуются права администратора");
        }
    }

    private AppUser findUser(String rawId) {
        UUID id = parseId(rawId);
        if (id == null) {
            throw GameException.notFound("Пользователь не найден: " + rawId);
        }
        return users.findById(id)
                .orElseThrow(() -> GameException.notFound("Пользователь не найден: " + rawId));
    }

    private AppUser lockUser(String rawId) {
        UUID id = parseId(rawId);
        if (id == null) {
            throw GameException.notFound("Пользователь не найден: " + rawId);
        }
        return users.findByIdForUpdate(id)
                .orElseThrow(() -> GameException.notFound("Пользователь не найден: " + rawId));
    }

    private UUID parseId(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(rawId.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
