package app.web;

import app.domain.GameException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * Переводит ошибки предметной области в HTTP-ответы.
 * Формат тела такой же, как в первом задании: {"error": "...", "message": "..."}.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(GameException.class)
    public ResponseEntity<Map<String, String>> handleGame(GameException e) {
        HttpStatus status;
        String error;
        switch (e.getType()) {
            case BAD_REQUEST -> {
                status = HttpStatus.BAD_REQUEST;
                error = "bad_request";
            }
            case NOT_FOUND -> {
                status = HttpStatus.NOT_FOUND;
                error = "not_found";
            }
            default -> {
                status = HttpStatus.CONFLICT;
                error = "conflict";
            }
        }
        return ResponseEntity.status(status).body(Map.of("error", error, "message", e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleBadJson(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest()
                .body(Map.of("error", "bad_json", "message", "Не удалось разобрать JSON"));
    }
}
