package app.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record DamageRequest(
        @NotNull(message = "Поле amount обязательно")
        @Min(value = 1, message = "amount должен быть от 1 до 1000")
        @Max(value = 1000, message = "amount должен быть от 1 до 1000")
        Integer amount) {
}
