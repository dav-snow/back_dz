package app;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Общая обработка ошибок и вспомогательные методы для обработчиков.
 */
public abstract class BaseHandler implements HttpHandler {

    @Override
    public final void handle(HttpExchange exchange) {
        try {
            handleRequest(exchange);
        } catch (GameException e) {
            int status = 409;
            String error = "conflict";
            if (e.getType() == GameException.Type.BAD_REQUEST) {
                status = 400;
                error = "bad_request";
            } else if (e.getType() == GameException.Type.NOT_FOUND) {
                status = 404;
                error = "not_found";
            }
            sendErrorSafe(exchange, status, error, e.getMessage());
        } catch (ApiException e) {
            sendErrorSafe(exchange, e.getStatus(), e.getError(), e.getMessage());
        } catch (JacksonException e) {
            sendErrorSafe(exchange, 400, "bad_json", "Не удалось разобрать JSON");
        } catch (Exception e) {
            System.err.println("Внутренняя ошибка: " + e);
            sendErrorSafe(exchange, 500, "internal_error", "Внутренняя ошибка сервера");
        } finally {
            exchange.close();
        }
    }

    protected abstract void handleRequest(HttpExchange exchange) throws Exception;

    protected void methodNotAllowed(HttpExchange exchange, String allow) {
        exchange.getResponseHeaders().set("Allow", allow);
        throw new ApiException(405, "method_not_allowed", "Метод не поддерживается");
    }

    protected Map<String, String> queryParams(HttpExchange exchange) {
        Map<String, String> params = new HashMap<>();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return params;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            String[] parts = pair.split("=", 2);
            String key = decode(parts[0]);
            String value = parts.length > 1 ? decode(parts[1]) : "";
            params.put(key, value);
        }
        return params;
    }

    private String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new ApiException(400, "bad_request", "Некорректные query-параметры");
        }
    }

    private void sendErrorSafe(HttpExchange exchange, int status, String error, String message) {
        try {
            Json.sendError(exchange, status, error, message);
        } catch (IOException ignored) {
            // клиент уже отключился — отвечать некуда
        }
    }
}
