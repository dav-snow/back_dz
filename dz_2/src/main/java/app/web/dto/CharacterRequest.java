package app.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CharacterRequest(
        @NotBlank(message = "Поле name обязательно и не должно быть пустым")
        @Size(max = 64, message = "Имя слишком длинное (максимум 64 символа)")
        String name,

        @NotBlank(message = "Поле kind обязательно (WARRIOR или MAGE)")
        String kind) {
}
