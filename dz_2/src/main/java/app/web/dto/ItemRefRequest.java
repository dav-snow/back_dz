package app.web.dto;

import jakarta.validation.constraints.NotBlank;

public record ItemRefRequest(@NotBlank(message = "Поле itemId обязательно") String itemId) {
}
