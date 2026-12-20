package app.web;

import app.domain.GameException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {

    private ResponseEntity<Map<String, String>> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(Map.of("error", code, "message", message));
    }

    // Ошибки наших правил (сервис бросает GameException).
    @ExceptionHandler(GameException.class)
    public ResponseEntity<Map<String, String>> onGameException(GameException e) {
        if (e.getType() == GameException.Type.BAD_REQUEST) {
            return error(HttpStatus.BAD_REQUEST, "bad_request", e.getMessage());
        }
        if (e.getType() == GameException.Type.FORBIDDEN) {
            return error(HttpStatus.FORBIDDEN, "forbidden", e.getMessage());
        }
        if (e.getType() == GameException.Type.NOT_FOUND) {
            return error(HttpStatus.NOT_FOUND, "not_found", e.getMessage());
        }
        return error(HttpStatus.CONFLICT, "conflict", e.getMessage());
    }

    // Отказ проверки прав на уровне Spring Security (если исключение дошло до
    // контроллера, например из @PreAuthorize): тот же 403 и тот же формат.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> onAccessDenied(AccessDeniedException e) {
        return error(HttpStatus.FORBIDDEN, "forbidden", "Недостаточно прав");
    }

    // Ошибка аутентификации, дошедшая до контроллера.
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, String>> onAuthentication(AuthenticationException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"game\"")
                .body(Map.of("error", "unauthorized", "message", "Требуется аутентификация"));
    }

    // Тело не читается: битый JSON или пусто.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> onBadJson(HttpMessageNotReadableException e) {
        return error(HttpStatus.BAD_REQUEST, "bad_json", "Не удалось разобрать JSON");
    }

    // Не прошла валидация аннотациями (@Valid).
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> onValidation(MethodArgumentNotValidException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String message = "Некорректные данные запроса";
        if (fieldError != null && fieldError.getDefaultMessage() != null) {
            message = fieldError.getDefaultMessage();
        }
        return error(HttpStatus.BAD_REQUEST, "bad_request", message);
    }

    // Например /items?free=maybe — Spring не смог привести строку к Boolean.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> onTypeMismatch(MethodArgumentTypeMismatchException e) {
        return error(HttpStatus.BAD_REQUEST, "bad_request",
                "Неверное значение параметра " + e.getName() + ": " + e.getValue());
    }

    @ExceptionHandler(PayloadSizeFilter.PayloadTooLargeException.class)
    public ResponseEntity<Map<String, String>> onPayloadTooLarge() {
        return error(HttpStatus.CONTENT_TOO_LARGE, "payload_too_large", "Тело запроса слишком большое");
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<Void> onNotAcceptable() {
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).build();
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, String>> onMediaType(HttpMediaTypeNotSupportedException e) {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "unsupported_media_type",
                "Ожидается Content-Type: application/json");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, String>> onMethod(HttpRequestMethodNotSupportedException e) {
        HttpHeaders headers = new HttpHeaders();
        if (e.getSupportedHttpMethods() != null) {
            headers.setAllow(e.getSupportedHttpMethods());
        }
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .headers(headers)
                .body(Map.of("error", "method_not_allowed", "message", "Метод не поддерживается"));
    }

    // Запрос на путь, для которого нет ни контроллера, ни статики.
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> onNoResource(NoResourceFoundException e) {
        return error(HttpStatus.NOT_FOUND, "not_found", "Неизвестный путь");
    }

    // Конфликт версий (@Version), таймаут пессимистичной блокировки или deadlock.
    @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<Map<String, String>> onConcurrencyFailure(ConcurrencyFailureException e) {
        return error(HttpStatus.CONFLICT, "conflict",
                "Данные уже изменил другой запрос, повторите попытку");
    }

    // Страховка схемы: внешний ключ или уникальный слот не дали записать мусор.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> onDataIntegrity(DataIntegrityViolationException e) {
        return error(HttpStatus.CONFLICT, "conflict", "Нарушена целостность данных");
    }

    // Чего-то не предусмотрели — не роняем сервер, отдаём 500 в том же формате.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> onUnexpected(Exception e) {
        System.err.println("Внутренняя ошибка: " + e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "Внутренняя ошибка сервера");
    }
}
