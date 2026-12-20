package app.web.dto;

import jakarta.validation.constraints.NotBlank;

public record SlotRequest(@NotBlank(message = "Поле slot обязательно") String slot) {
}
