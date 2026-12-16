package app.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CharacterRequest(
        @NotBlank(message = "Поле name обязательно и не должно быть пустым")
        @Size(max = 64, message = "Имя слишком длинное (максимум 64 символа)")
        String name,

        @NotBlank(message = "Поле kind обязательно (WARRIOR или MAGE)")
        String kind,

        // Необязательное поле: при создании без него уровень равен 1, при
        // обновлении без него текущий уровень не меняется.
        @Min(value = 1, message = "level должен быть от 1 до 100")
        @Max(value = 100, message = "level должен быть от 1 до 100")
        Integer level) {
}
