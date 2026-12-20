package app.service;

import app.domain.Character;

/**
 * Результат передачи предмета: состояние обоих персонажей после операции.
 * Возвращается сервисом, а контроллер сам решает, как это показать в JSON.
 */
public record TransferResult(Character from, Character to) {
}
