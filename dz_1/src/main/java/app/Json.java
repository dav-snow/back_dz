package app;

import com.sun.net.httpserver.HttpExchange;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Чтение JSON из запроса и запись JSON в ответ.
 */
public final class Json {

    private static final int MAX_BODY_SIZE = 1_000_000;
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private Json() {
    }

    public static <T> T readBody(HttpExchange exchange, Class<T> type) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.toLowerCase().startsWith("application/json")) {
            throw new ApiException(415, "unsupported_media_type", "Ожидается Content-Type: application/json");
        }

        byte[] body = readAll(exchange.getRequestBody());
        if (body.length == 0) {
            throw new ApiException(400, "bad_request", "Пустое тело запроса");
        }
        return MAPPER.readValue(new String(body, java.nio.charset.StandardCharsets.UTF_8), type);
    }

    private static byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int read = input.read(chunk);
        while (read != -1) {
            buffer.write(chunk, 0, read);
            if (buffer.size() > MAX_BODY_SIZE) {
                throw new ApiException(413, "payload_too_large", "Тело запроса слишком большое");
            }
            read = input.read(chunk);
        }
        return buffer.toByteArray();
    }

    public static void send(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = MAPPER.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    public static void sendNoContent(HttpExchange exchange) throws IOException {
        exchange.sendResponseHeaders(204, -1);
    }

    public static void sendError(HttpExchange exchange, int status, String error, String message) throws IOException {
        send(exchange, status, new ErrorBody(error, message));
    }

    public static class ErrorBody {

        private final String error;
        private final String message;

        public ErrorBody(String error, String message) {
            this.error = error;
            this.message = message;
        }

        public String getError() {
            return error;
        }

        public String getMessage() {
            return message;
        }
    }
}
