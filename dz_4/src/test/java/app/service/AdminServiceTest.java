package app.service;

import app.domain.AppUser;
import app.domain.GameException;
import app.domain.Role;
import app.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Операции администратора без Spring-контекста. Главное здесь — отказ обычному
 * пользователю происходит до любых изменений.
 */
@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private AppUserRepository users;

    private AdminService service;
    private AppUser admin;
    private AppUser alice;

    @BeforeEach
    void setUp() {
        service = new AdminService(users);
        admin = new AppUser("root", "hash", Role.ADMIN);
        alice = new AppUser("alice", "hash", Role.USER);
    }

    @Test
    void regularUserCannotListOrReadUsers() {
        assertForbidden(() -> service.listUsers(alice));
        assertForbidden(() -> service.getUser(alice, alice.getId().toString()));
        verifyNoInteractions(users);
    }

    @Test
    void regularUserCannotChangeOrDeleteUsers() {
        assertForbidden(() -> service.updateUser(alice, admin.getId().toString(), Role.USER, false));
        assertForbidden(() -> service.deleteUser(alice, admin.getId().toString()));

        verifyNoInteractions(users);
    }

    @Test
    void adminListsUsersSortedByName() {
        when(users.findAllByOrderByUsernameAsc()).thenReturn(List.of(alice, admin));

        assertThat(service.listUsers(admin)).containsExactly(alice, admin);
    }

    @Test
    void adminChangesRoleAndEnabledState() {
        when(users.findByIdForUpdate(alice.getId())).thenReturn(Optional.of(alice));

        AppUser updated = service.updateUser(admin, alice.getId().toString(), Role.ADMIN, false);

        assertThat(updated.getRole()).isEqualTo(Role.ADMIN);
        assertThat(updated.isEnabled()).isFalse();
    }

    @Test
    void adminMustSpecifyAtLeastOneField() {
        assertThatThrownBy(() -> service.updateUser(admin, alice.getId().toString(), null, null))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.BAD_REQUEST));
        verify(users, never()).findByIdForUpdate(any());
    }

    @Test
    void adminCannotBlockOrDemoteSelf() {
        when(users.findByIdForUpdate(admin.getId())).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.updateUser(admin, admin.getId().toString(), Role.USER, null))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.CONFLICT));
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.isEnabled()).isTrue();
    }

    @Test
    void adminCannotDeleteSelf() {
        when(users.findByIdForUpdate(admin.getId())).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.deleteUser(admin, admin.getId().toString()))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.CONFLICT));
        verify(users, never()).delete(any());
    }

    @Test
    void adminDeletesOtherUser() {
        when(users.findByIdForUpdate(alice.getId())).thenReturn(Optional.of(alice));

        service.deleteUser(admin, alice.getId().toString());

        verify(users).delete(alice);
    }

    @Test
    void rejectsUnknownOrMalformedUserId() {
        assertThatThrownBy(() -> service.getUser(admin, "not-a-uuid"))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.NOT_FOUND));
        when(users.findByIdForUpdate(alice.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteUser(admin, alice.getId().toString()))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.NOT_FOUND));
    }

    private void assertForbidden(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.FORBIDDEN));
    }
}
