package app.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ItemRequest(
        @NotBlank(message = "Поле name обязательно и не должно быть пустым")
        @Size(max = 64, message = "Имя слишком длинное (максимум 64 символа)")
        String name,

        String kind,

        String rarity,

        @NotNull(message = "Поле power обязательно")
        @Min(value = 1, message = "power должен быть от 1 до 1000")
        @Max(value = 1000, message = "power должен быть от 1 до 1000")
        Integer power) {
}
