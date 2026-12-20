package app.service;

import app.domain.AppUser;
import app.domain.GameException;
import app.domain.Role;
import app.repository.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AdminService {

    private final AppUserRepository users;

    public AdminService(AppUserRepository users) {
        this.users = users;
    }

    @Transactional
    public List<AppUser> listUsers(AppUser actor) {
        requireAdminForRead(actor);
        return users.findAllByOrderByUsernameAsc();
    }

    @Transactional
    public AppUser getUser(AppUser actor, String rawId) {
        requireAdminForRead(actor);
        return users.findById(parseId(rawId))
                .orElseThrow(() -> GameException.notFound("Пользователь не найден: " + rawId));
    }

    @Transactional
    public AppUser updateUser(AppUser actor, String rawId, Role role, Boolean enabled) {
        requireAdmin(actor);
        if (role == null && enabled == null) {
            throw GameException.badRequest("Нужно указать role и/или enabled");
        }
        AppUser target = lockOtherUser(actor, rawId);
        if (role != null) {
            target.setRole(role);
        }
        if (enabled != null) {
            target.setEnabled(enabled);
        }
        return target;
    }

    @Transactional
    public void deleteUser(AppUser actor, String rawId) {
        requireAdmin(actor);
        users.delete(lockOtherUser(actor, rawId));
    }

    private void requireAdmin(AppUser actor) {
        if (actor == null || !actor.isEnabled() || !actor.isAdmin()) {
            throw GameException.forbidden("Требуются права администратора");
        }
    }

    private void requireAdminForRead(AppUser actor) {
        requireAdmin(actor);
        if (users.findActiveForShare(actor.getId(), Role.ADMIN).isEmpty()) {
            throw GameException.forbidden("Требуются права администратора");
        }
    }

    private AppUser lockOtherUser(AppUser actor, String rawId) {
        UUID actorId = actor.getId();
        UUID targetId = parseId(rawId);
        if (actorId.equals(targetId)) {
            throw GameException.conflict("Нельзя изменять или удалять собственную учётную запись");
        }

        // Пока запрос ждал блокировки, другой администратор мог отозвать права инициатора.
        List<AppUser> locked = users.lockActorAndTarget(actorId, targetId);
        AppUser currentActor = locked.stream().filter(u -> u.getId().equals(actorId)).findFirst().orElse(null);
        requireAdmin(currentActor);
        return locked.stream().filter(u -> u.getId().equals(targetId)).findFirst()
                .orElseThrow(() -> GameException.notFound("Пользователь не найден: " + rawId));
    }

    private UUID parseId(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            throw GameException.notFound("Пользователь не найден: " + rawId);
        }
        try {
            return UUID.fromString(rawId.trim());
        } catch (IllegalArgumentException e) {
            throw GameException.notFound("Пользователь не найден: " + rawId);
        }
    }
}
