package app.web.dto;

/**
 * Результат передачи предмета: состояние обоих персонажей после операции.
 */
public record TransferResponse(CharacterResponse from, CharacterResponse to) {
}
