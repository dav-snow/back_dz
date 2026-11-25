package app;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.Map;

public class CharacterHandler extends BaseHandler {

    private final GameStore store;

    public CharacterHandler(GameStore store) {
        this.store = store;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws Exception {
        String path = exchange.getRequestURI().getPath();
        if (!path.equals("/characters") && !path.startsWith("/characters/")) {
            throw new ApiException(404, "not_found", "Неизвестный путь: " + path);
        }

        String rest = path.substring("/characters".length());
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

        if (parts.length == 2) {
            if (!method.equals("POST")) {
                methodNotAllowed(exchange, "POST");
                return;
            }
            String id = parts[0];
            String action = parts[1];
            if (action.equals("equip")) {
                equip(exchange, id);
            } else if (action.equals("unequip")) {
                unequip(exchange, id);
            } else if (action.equals("use")) {
                use(exchange, id);
            } else if (action.equals("damage")) {
                damage(exchange, id);
            } else {
                throw new ApiException(404, "not_found", "Неизвестное действие: " + action);
            }
            return;
        }

        throw new ApiException(404, "not_found", "Неизвестный путь: " + path);
    }

    private void list(HttpExchange exchange) throws IOException {
        Map<String, String> params = queryParams(exchange);
        String kindValue = params.get("kind");
        CharacterKind kind = null;
        if (kindValue != null && !kindValue.isBlank()) {
            try {
                kind = CharacterKind.valueOf(kindValue.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw GameException.badRequest("Неизвестный kind: " + kindValue);
            }
        }
        Json.send(exchange, 200, store.getCharacters(kind));
    }

    private void create(HttpExchange exchange) throws IOException {
        CharacterBody body = Json.readBody(exchange, CharacterBody.class);
        Character character = store.createCharacter(body.name, body.kind);
        exchange.getResponseHeaders().set("Location", "/characters/" + character.getId());
        Json.send(exchange, 201, character);
    }

    private void get(HttpExchange exchange, String id) throws IOException {
        Json.send(exchange, 200, store.getCharacter(id));
    }

    private void update(HttpExchange exchange, String id) throws IOException {
        CharacterBody body = Json.readBody(exchange, CharacterBody.class);
        Json.send(exchange, 200, store.updateCharacter(id, body.name, body.kind));
    }

    private void delete(HttpExchange exchange, String id) throws IOException {
        store.deleteCharacter(id);
        Json.sendNoContent(exchange);
    }

    private void equip(HttpExchange exchange, String id) throws IOException {
        ItemRefBody body = Json.readBody(exchange, ItemRefBody.class);
        Json.send(exchange, 200, store.equip(id, body.itemId));
    }

    private void unequip(HttpExchange exchange, String id) throws IOException {
        SlotBody body = Json.readBody(exchange, SlotBody.class);
        Json.send(exchange, 200, store.unequip(id, body.slot));
    }

    private void use(HttpExchange exchange, String id) throws IOException {
        ItemRefBody body = Json.readBody(exchange, ItemRefBody.class);
        Json.send(exchange, 200, store.useItem(id, body.itemId));
    }

    private void damage(HttpExchange exchange, String id) throws IOException {
        DamageBody body = Json.readBody(exchange, DamageBody.class);
        Json.send(exchange, 200, store.damage(id, body.amount));
    }
}
