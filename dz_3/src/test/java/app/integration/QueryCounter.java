package app.integration;

import org.hibernate.resource.jdbc.spi.StatementInspector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Считает и запоминает SQL-запросы, которые Hibernate отправляет в базу.
 * Нужен, чтобы проверить отсутствие N+1 на списках и убедиться, что откат
 * действительно происходит после отправки UPDATE.
 */
public class QueryCounter implements StatementInspector {

    private static final AtomicInteger COUNT = new AtomicInteger();
    private static final List<String> STATEMENTS = Collections.synchronizedList(new ArrayList<>());

    @Override
    public String inspect(String sql) {
        COUNT.incrementAndGet();
        STATEMENTS.add(sql);
        return sql;
    }

    public static void reset() {
        COUNT.set(0);
        STATEMENTS.clear();
    }

    public static int count() {
        return COUNT.get();
    }

    public static List<String> statements() {
        synchronized (STATEMENTS) {
            return new ArrayList<>(STATEMENTS);
        }
    }
}
