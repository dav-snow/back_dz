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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Регистрация без Spring-контекста: репозиторий — мок, кодировщик настоящий.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AppUserRepository users;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(users, encoder);
    }

    @Test
    void registersRegularUserWithHashedPassword() {
        when(users.existsByUsernameIgnoreCase("alice")).thenReturn(false);
        when(users.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AppUser user = service.register("  alice  ", "password123");

        assertThat(user.getUsername()).isEqualTo("alice");
        assertThat(user.getRole()).isEqualTo(Role.USER);
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.getPasswordHash()).isNotEqualTo("password123");
        assertThat(encoder.matches("password123", user.getPasswordHash())).isTrue();
    }

    @Test
    void rejectsDuplicateUsernameIgnoringCase() {
        when(users.existsByUsernameIgnoreCase("Alice")).thenReturn(true);

        assertThatThrownBy(() -> service.register("Alice", "password123"))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.CONFLICT))
                .hasMessageContaining("Логин уже занят");
        verify(users, never()).save(any());
    }

    @Test
    void rejectsBlankOrTooShortUsername() {
        assertThatThrownBy(() -> service.register("   ", "password123"))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("username");
        assertThatThrownBy(() -> service.register("ab", "password123"))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("username");
        verify(users, never()).save(any());
    }

    @Test
    void rejectsUsernameWithUnsupportedCharacters() {
        assertThatThrownBy(() -> service.register("алиса", "password123"))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("username");
        assertThatThrownBy(() -> service.register("alice smith", "password123"))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("username");
        verify(users, never()).save(any());
    }

    @Test
    void rejectsTooShortOrTooLongPassword() {
        assertThatThrownBy(() -> service.register("alice", "short"))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не короче 8");
        assertThatThrownBy(() -> service.register("alice", "x".repeat(73)))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("не длиннее 72");
        verify(users, never()).save(any());
    }

    @Test
    void countsUnicodeCodePointsWithinTheBcryptByteLimit() {
        assertThatThrownBy(() -> service.checkPassword("😀".repeat(7)))
                .isInstanceOf(GameException.class).hasMessageContaining("не короче 8");
        service.checkPassword("😀".repeat(8));
        service.checkPassword("я".repeat(36));
        assertThatThrownBy(() -> service.checkPassword("😀".repeat(18) + "a"))
                .isInstanceOf(GameException.class).hasMessageContaining("72 байт");
    }

    @Test
    void rejectsBlankPassword() {
        assertThatThrownBy(() -> service.register("alice", "   "))
                .isInstanceOf(GameException.class)
                .hasMessageContaining("password");
    }

    @Test
    void rejectsPasswordOverBcryptByteLimitEvenWhenCharacterCountFits() {
        assertThatThrownBy(() -> service.register("alice", "я".repeat(37)))
                .isInstanceOfSatisfying(GameException.class,
                        e -> assertThat(e.getType()).isEqualTo(GameException.Type.BAD_REQUEST))
                .hasMessageContaining("72 байт");
        verify(users, never()).save(any());
    }
}
