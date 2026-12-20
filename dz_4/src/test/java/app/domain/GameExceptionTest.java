package app.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Простая проверка фабрик исключения: код ответа в веб-слое зависит от типа.
class GameExceptionTest {

    @Test
    void badRequestFactorySetsType() {
        GameException e = GameException.badRequest("нет поля");

        assertEquals(GameException.Type.BAD_REQUEST, e.getType());
        assertEquals("нет поля", e.getMessage());
    }

    @Test
    void notFoundFactorySetsType() {
        GameException e = GameException.notFound("нет ресурса");

        assertEquals(GameException.Type.NOT_FOUND, e.getType());
    }

    @Test
    void forbiddenFactorySetsType() {
        GameException e = GameException.forbidden("нет доступа");

        assertEquals(GameException.Type.FORBIDDEN, e.getType());
        assertEquals("нет доступа", e.getMessage());
    }

    @Test
    void conflictFactorySetsType() {
        GameException e = GameException.conflict("нарушено правило");

        assertEquals(GameException.Type.CONFLICT, e.getType());
    }

    @Test
    void exceptionIsRuntime() {
        assertTrue(RuntimeException.class.isAssignableFrom(GameException.class));
    }
}
