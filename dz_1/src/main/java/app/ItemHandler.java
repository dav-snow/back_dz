package app;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.Map;

public class ItemHandler extends BaseHandler {

    private final GameStore store;

    public ItemHandler(GameStore store) {
        this.store = store;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws Exception {
        String path = exchange.getRequestURI().getPath();
        if (!path.equals("/items") && !path.startsWith("/items/")) {
            throw new ApiException(404, "not_found", "Неизвестный путь: " + path);
        }

        String rest = path.substring("/items".length());
        if (rest.startsWith("/")) {
            rest = rest.substring(1);
        }
        if (rest.endsWith("/")) {
            rest = rest.substring(0, rest.length() - 1);
        }
        String[] parts = rest.isEmpty() ? new String[0] : rest.split("/");
        String method = exchange.getRequestMethod();

        if (parts.length == 0) {
            if (method.equals("GET")) {
                list(exchange);
            } else if (method.equals("POST")) {
                create(exchange);
            } else {
                methodNotAllowed(exchange, "GET, POST");
            }
            return;
        }

        if (parts.length == 1) {
            String id = parts[0];
            if (method.equals("GET")) {
                get(exchange, id);
            } else if (method.equals("PUT")) {
                update(exchange, id);
            } else if (method.equals("DELETE")) {
                delete(exchange, id);
            } else {
                methodNotAllowed(exchange, "GET, PUT, DELETE");
            }
            return;
        }

        throw new ApiException(404, "not_found", "Неизвестный путь: " + path);
    }

    private void list(HttpExchange exchange) throws IOException {
        Map<String, String> params = queryParams(exchange);

        ItemKind kind = null;
        String kindValue = params.get("kind");
        if (kindValue != null && !kindValue.isBlank()) {
            try {
                kind = ItemKind.valueOf(kindValue.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw GameException.badRequest("Неизвестный kind: " + kindValue);
            }
        }

        ItemRarity rarity = null;
        String rarityValue = params.get("rarity");
        if (rarityValue != null && !rarityValue.isBlank()) {
            try {
                rarity = ItemRarity.valueOf(rarityValue.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw GameException.badRequest("Неизвестная rarity: " + rarityValue);
            }
        }

        Boolean free = null;
        String freeValue = params.get("free");
        if (freeValue != null && !freeValue.isBlank()) {
            if (freeValue.equalsIgnoreCase("true")) {
                free = Boolean.TRUE;
            } else if (freeValue.equalsIgnoreCase("false")) {
                free = Boolean.FALSE;
            } else {
                throw GameException.badRequest("free должен быть true или false");
            }
        }

        Json.send(exchange, 200, store.getItems(kind, rarity, free));
    }

    private void create(HttpExchange exchange) throws IOException {
        ItemBody body = Json.readBody(exchange, ItemBody.class);
        GameItem item = store.createItem(body.name, body.kind, body.rarity, body.power);
        exchange.getResponseHeaders().set("Location", "/items/" + item.getId());
        Json.send(exchange, 201, item);
    }

    private void get(HttpExchange exchange, String id) throws IOException {
        Json.send(exchange, 200, store.getItem(id));
    }

    private void update(HttpExchange exchange, String id) throws IOException {
        ItemBody body = Json.readBody(exchange, ItemBody.class);
        Json.send(exchange, 200, store.updateItem(id, body.name, body.kind, body.rarity, body.power));
    }

    private void delete(HttpExchange exchange, String id) throws IOException {
        store.deleteItem(id);
        Json.sendNoContent(exchange);
    }
}
