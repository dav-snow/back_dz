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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
        when(users.findActiveForShare(admin.getId(), Role.ADMIN)).thenReturn(Optional.of(admin));
        when(users.findAllByOrderByUsernameAsc()).thenReturn(List.of(alice, admin));

        assertThat(service.listUsers(admin)).containsExactly(alice, admin);
    }

    @Test
    void adminChangesRoleAndEnabledState() {
        when(users.lockActorAndTarget(admin.getId(), alice.getId())).thenReturn(List.of(alice, admin));

        AppUser updated = service.updateUser(admin, alice.getId().toString(), Role.ADMIN, false);

        assertThat(updated.getRole()).isEqualTo(Role.ADMIN);
        assertThat(updated.isEnabled()).isFalse();
    }

    @Test
    void adminMustSpecifyAtLeastOneField() {
        assertThatThrownBy(() -> service.updateUser(admin, alice.getId().toString(), null, null))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.BAD_REQUEST));
        verifyNoInteractions(users);
    }

    @Test
    void adminCannotBlockOrDemoteSelf() {
        assertThatThrownBy(() -> service.updateUser(admin, admin.getId().toString(), Role.USER, null))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.CONFLICT));
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.isEnabled()).isTrue();
        verifyNoInteractions(users);
    }

    @Test
    void adminCannotDeleteSelf() {
        assertThatThrownBy(() -> service.deleteUser(admin, admin.getId().toString()))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.CONFLICT));
        verifyNoInteractions(users);
    }

    @Test
    void adminDeletesOtherUser() {
        when(users.lockActorAndTarget(admin.getId(), alice.getId())).thenReturn(List.of(admin, alice));

        service.deleteUser(admin, alice.getId().toString());

        verify(users).delete(alice);
    }

    @Test
    void rejectsUnknownOrMalformedUserId() {
        when(users.findActiveForShare(admin.getId(), Role.ADMIN)).thenReturn(Optional.of(admin));
        assertThatThrownBy(() -> service.getUser(admin, "not-a-uuid"))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.NOT_FOUND));
        when(users.lockActorAndTarget(admin.getId(), alice.getId())).thenReturn(List.of(admin));
        assertThatThrownBy(() -> service.deleteUser(admin, alice.getId().toString()))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.NOT_FOUND));
    }

    @Test
    void disabledAdminCannotManageUsers() {
        admin.setEnabled(false);

        assertForbidden(() -> service.listUsers(admin));
        assertForbidden(() -> service.getUser(admin, alice.getId().toString()));
        assertForbidden(() -> service.updateUser(admin, alice.getId().toString(), Role.ADMIN, null));
        assertForbidden(() -> service.deleteUser(admin, alice.getId().toString()));
        verifyNoInteractions(users);
    }

    @Test
    void demotionAfterAuthenticationRevokesWriteAccess() {
        AppUser principal = authenticatedAdmin();
        admin.setRole(Role.USER);
        when(users.lockActorAndTarget(admin.getId(), alice.getId())).thenReturn(List.of(admin, alice));

        assertCannotModifyAlice(principal);
    }

    @Test
    void disablingAfterAuthenticationRevokesWriteAccess() {
        AppUser principal = authenticatedAdmin();
        admin.setEnabled(false);
        when(users.lockActorAndTarget(admin.getId(), alice.getId())).thenReturn(List.of(alice, admin));

        assertCannotModifyAlice(principal);
    }

    @Test
    void deletedAdminCannotUseEarlierAuthentication() {
        when(users.lockActorAndTarget(admin.getId(), alice.getId())).thenReturn(List.of(alice));

        assertCannotModifyAlice(admin);
    }

    private AppUser authenticatedAdmin() {
        AppUser principal = mock(AppUser.class);
        when(principal.getId()).thenReturn(admin.getId());
        when(principal.isAdmin()).thenReturn(true);
        when(principal.isEnabled()).thenReturn(true);
        return principal;
    }

    private void assertCannotModifyAlice(AppUser principal) {
        assertForbidden(() -> service.updateUser(principal, alice.getId().toString(), Role.ADMIN, false));
        assertForbidden(() -> service.deleteUser(principal, alice.getId().toString()));
        assertThat(alice.getRole()).isEqualTo(Role.USER);
        assertThat(alice.isEnabled()).isTrue();
        verify(users, never()).delete(any());
    }

    private void assertForbidden(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.FORBIDDEN));
    }
}
