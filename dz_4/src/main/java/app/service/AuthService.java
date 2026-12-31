package app.service;

import app.domain.AppUser;
import app.domain.GameException;
import app.domain.Role;
import app.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Регистрация пользователей. Никакого Spring-контекста для правил не нужно:
 * репозиторий и кодировщик паролей приходят в конструктор.
 */
@Service
public class AuthService {

    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_PASSWORD_LENGTH = 72;
    private static final int MIN_USERNAME_LENGTH = 3;
    private static final int MAX_USERNAME_LENGTH = 64;
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]+$");

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public AuthService(AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Создаёт обычного пользователя. Логин уникален без учёта регистра:
     * обычная проверка даёт понятную ошибку, а уникальный индекс в базе
     * закрывает гонку двух одновременных регистраций.
     */
    @Transactional
    public AppUser register(String username, String password) {
        String checkedUsername = checkUsername(username);
        checkPassword(password);
        if (users.existsByUsernameIgnoreCase(checkedUsername)) {
            throw GameException.conflict("Логин уже занят: " + checkedUsername);
        }
        AppUser user = new AppUser(checkedUsername, passwordEncoder.encode(password), Role.USER);
        return users.save(user);
    }

    public String checkUsername(String value) {
        if (value == null || value.isBlank()) {
            throw GameException.badRequest("Поле username обязательно и не должно быть пустым");
        }
        String trimmed = value.trim();
        if (trimmed.length() < MIN_USERNAME_LENGTH || trimmed.length() > MAX_USERNAME_LENGTH) {
            throw GameException.badRequest(
                    "username должен быть от " + MIN_USERNAME_LENGTH + " до " + MAX_USERNAME_LENGTH + " символов");
        }
        if (!USERNAME_PATTERN.matcher(trimmed).matches()) {
            throw GameException.badRequest(
                    "username может содержать только латинские буквы, цифры, точку, дефис и подчёркивание");
        }
        return trimmed;
    }

    public void checkPassword(String password) {
        if (password == null || password.isBlank()) {
            throw GameException.badRequest("Поле password обязательно и не должно быть пустым");
        }
        if (password.codePointCount(0, password.length()) < MIN_PASSWORD_LENGTH) {
            throw GameException.badRequest(
                    "Пароль должен быть не короче " + MIN_PASSWORD_LENGTH + " символов");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_LENGTH) {
            throw GameException.badRequest(
                    "Пароль должен быть не длиннее " + MAX_PASSWORD_LENGTH + " байт в UTF-8");
        }
    }
}
