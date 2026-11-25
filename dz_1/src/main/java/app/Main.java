package app;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public class Main {

    private static final int PORT = 8080;

    public static void main(String[] args) throws IOException {
        GameStore store = new GameStore();

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);

        // Каждый контекст — это префикс пути и обработчик для него.
        server.createContext("/ping", new PingHandler());
        server.createContext("/characters", new CharacterHandler(store));
        server.createContext("/items", new ItemHandler(store));
        server.createContext("/", new NotFoundHandler());

        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("Сервер запущен: http://localhost:" + PORT + "/ping");
    }
}
