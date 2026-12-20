package app.web.dto;

import app.domain.AppUser;

/**
 * Публичное представление учётной записи. Хэш пароля сюда не попадает.
 */
public record UserResponse(String id, String username, String role, boolean enabled) {

    public static UserResponse of(AppUser user) {
        return new UserResponse(
                user.getId().toString(),
                user.getUsername(),
                user.getRole().name(),
                user.isEnabled());
    }
}
