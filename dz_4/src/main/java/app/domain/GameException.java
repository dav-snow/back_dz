package app.domain;

/**
 * Нарушение правил предметной области. HTTP-код тут не хранится:
 * за него отвечает веб-слой.
 */
public class GameException extends RuntimeException {

    public enum Type {
        BAD_REQUEST,
        FORBIDDEN,
        NOT_FOUND,
        CONFLICT
    }

    private final Type type;

    public GameException(Type type, String message) {
        super(message);
        this.type = type;
    }

    public Type getType() {
        return type;
    }

    public static GameException badRequest(String message) {
        return new GameException(Type.BAD_REQUEST, message);
    }

    public static GameException forbidden(String message) {
        return new GameException(Type.FORBIDDEN, message);
    }

    public static GameException notFound(String message) {
        return new GameException(Type.NOT_FOUND, message);
    }

    public static GameException conflict(String message) {
        return new GameException(Type.CONFLICT, message);
    }
}
