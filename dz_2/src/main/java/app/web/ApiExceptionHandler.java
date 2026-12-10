package app.web;

import app.domain.GameException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

/**
 * Переводит ошибки в HTTP-ответы единого формата: {"error": "...", "message": "..."}.
 * Такой же формат был в первом задании.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static ResponseEntity<Map<String, String>> of(HttpStatus status, String error, String message) {
        return ResponseEntity.status(status).body(Map.of("error", error, "message", message));
    }

    // ------------------------------------------------------- предметная логика

    @ExceptionHandler(GameException.class)
    public ResponseEntity<Map<String, String>> handleGame(GameException e) {
        return switch (e.getType()) {
            case BAD_REQUEST -> of(HttpStatus.BAD_REQUEST, "bad_request", e.getMessage());
            case NOT_FOUND -> of(HttpStatus.NOT_FOUND, "not_found", e.getMessage());
            case CONFLICT -> of(HttpStatus.CONFLICT, "conflict", e.getMessage());
        };
    }

    // ------------------------------------------------------------- разбор запроса

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleBadJson(HttpMessageNotReadableException e) {
        return of(HttpStatus.BAD_REQUEST, "bad_json", "Не удалось разобрать JSON");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String message = fieldError != null && fieldError.getDefaultMessage() != null
                ? fieldError.getDefaultMessage()
                : "Некорректные данные запроса";
        return of(HttpStatus.BAD_REQUEST, "bad_request", message);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return of(HttpStatus.BAD_REQUEST, "bad_request",
                "Неверное значение параметра " + e.getName() + ": " + e.getValue());
    }

    // -------------------------------------------------------------- протокол HTTP

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, String>> handleMediaType(HttpMediaTypeNotSupportedException e) {
        return of(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "unsupported_media_type",
                "Ожидается Content-Type: application/json");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, String>> handleMethod(HttpRequestMethodNotSupportedException e) {
        HttpHeaders headers = new HttpHeaders();
        if (e.getSupportedHttpMethods() != null) {
            headers.setAllow(e.getSupportedHttpMethods());
        }
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .headers(headers)
                .body(Map.of("error", "method_not_allowed", "message", "Метод не поддерживается"));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> handleNoResource(NoResourceFoundException e) {
        return of(HttpStatus.NOT_FOUND, "not_found", "Неизвестный путь");
    }

    // ------------------------------------------------------------- непредвиденное

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleUnexpected(Exception e) {
        System.err.println("Внутренняя ошибка: " + e);
        return of(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "Внутренняя ошибка сервера");
    }
}
