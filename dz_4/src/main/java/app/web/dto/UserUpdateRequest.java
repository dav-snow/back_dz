package app.web.dto;

import app.domain.Role;

/**
 * Изменение учётной записи администратором: роль и/или блокировка.
 * Оба поля необязательны, но хотя бы одно должно быть указано (проверяет сервис).
 */
public record UserUpdateRequest(Role role, Boolean enabled) {
}
