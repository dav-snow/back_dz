package app.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Поле username обязательно и не должно быть пустым")
        @Size(max = 64, message = "username слишком длинный (максимум 64 символа)")
        String username,

        @NotBlank(message = "Поле password обязательно и не должно быть пустым")
        String password) {
}
