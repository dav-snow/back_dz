package app;

import com.sun.net.httpserver.HttpExchange;

/**
 * Отвечает на пути, для которых нет своего обработчика.
 */
public class NotFoundHandler extends BaseHandler {

    @Override
    protected void handleRequest(HttpExchange exchange) {
        throw new ApiException(404, "not_found", "Неизвестный путь: " + exchange.getRequestURI().getPath());
    }
}
