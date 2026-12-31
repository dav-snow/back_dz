package app.web.dto;

import jakarta.validation.constraints.NotBlank;

public record TransferRequest(
        @NotBlank(message = "Поле itemId обязательно") String itemId,
        @NotBlank(message = "Поле toCharacterId обязательно") String toCharacterId) {
}
