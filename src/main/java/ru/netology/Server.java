
package ru.netology;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

public class Server {
    private static final int DEFAULT_PORT = 9999;
    private static final int THREAD_POOL_SIZE = 64;
    private static final List<String> VALID_PATHS = List.of(
            "/index.html", "/spring.svg", "/spring.png",
            "/resources.html", "/styles.css", "/app.js",
            "/links.html", "/forms.html", "/classic.html",
            "/events.html", "/events.js"
    );

    private static final Logger logger = Logger.getLogger(Server.class.getName());

    private final String serverName;
    private final int port;
    private final ExecutorService threadPool;
    private volatile boolean isRunning;
    private ServerSocket serverSocket;

    // Конструкторы
    public Server(String serverName) {
        this(serverName, DEFAULT_PORT);
    }

    public Server(String serverName, int port) {
        this.serverName = serverName;
        this.port = port;
        this.threadPool = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        this.isRunning = false;
    }

    public void start() {
        isRunning = true;

        try {
            serverSocket = new ServerSocket(port);
            logger.info(String.format("%s запущен на порту %d с пулом из %d потоков",
                    serverName, port, THREAD_POOL_SIZE));

            // Основной цикл принятия подключений
            while (isRunning) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    // Отправляем обработку в пул потоков
                    threadPool.submit(() -> handleClient(clientSocket));
                } catch (IOException e) {
                    if (isRunning) {
                        logger.log(Level.SEVERE, "Ошибка при принятии подключения", e);
                    }
                }
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Не удалось запустить сервер", e);
        }
    }

    private void handleClient(Socket clientSocket) {
        logger.info(String.format("%s обрабатывает клиента в потоке: %s",
                serverName, Thread.currentThread().getName()));

        try (clientSocket;
             BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
             BufferedOutputStream out = new BufferedOutputStream(clientSocket.getOutputStream())) {

            // Читаем request line
            final var requestLine = in.readLine();
            if (requestLine == null) {
                logger.warning("Клиент закрыл соединение без запроса");
                return;
            }

            // Разбираем запрос
            final var parts = requestLine.split(" ");
            if (parts.length != 3) {
                logger.warning("Некорректный формат запроса: " + requestLine);
                sendErrorResponse(out, 400, "Bad Request");
                return;
            }

            final var method = parts[0];
            final var path = parts[1];
            final var version = parts[2];

            // Проверяем метод
            if (!"GET".equalsIgnoreCase(method)) {
                sendErrorResponse(out, 405, "Method Not Allowed");
                return;
            }

            // Обрабатываем запрос
            processRequest(path, out);

        } catch (IOException e) {
            logger.log(Level.WARNING, "Ошибка при обработке клиента", e);
        }

        logger.info(String.format("%s завершил обработку клиента", serverName));
    }

    private void processRequest(String path, BufferedOutputStream out) throws IOException {
        if (!VALID_PATHS.contains(path)) {
            sendErrorResponse(out, 404, "Not Found");
            return;
        }

        final var filePath = Path.of(".", "public", path);
        final var mimeType = Files.probeContentType(filePath);

        if (path.equals("/classic.html")) {
            serveDynamicPage(filePath, mimeType, out);
        } else {
            serveStaticFile(filePath, mimeType, out);
        }
    }

    private void serveStaticFile(Path filePath, String mimeType, BufferedOutputStream out)
            throws IOException {
        final var length = Files.size(filePath);

        String response = String.format(
                "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: %s\r\n" +
                        "Content-Length: %d\r\n" +
                        "Connection: close\r\n" +
                        "\r\n",
                mimeType, length
        );

        out.write(response.getBytes());
        Files.copy(filePath, out);
        out.flush();

        logger.info("Отправлен файл: " + filePath);
    }

    private void serveDynamicPage(Path filePath, String mimeType, BufferedOutputStream out)
            throws IOException {
        final var template = Files.readString(filePath);
        final var content = template.replace(
                "{time}",
                LocalDateTime.now().toString()
        ).getBytes();

        String response = String.format(
                "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: %s\r\n" +
                        "Content-Length: %d\r\n" +
                        "Connection: close\r\n" +
                        "\r\n",
                mimeType, content.length
        );

        out.write(response.getBytes());
        out.write(content);
        out.flush();

        logger.info("Отправлена динамическая страница: " + filePath);
    }

    private void sendErrorResponse(BufferedOutputStream out, int statusCode, String statusMessage)
            throws IOException {
        String response = String.format(
                "HTTP/1.1 %d %s\r\n" +
                        "Content-Length: 0\r\n" +
                        "Connection: close\r\n" +
                        "\r\n",
                statusCode, statusMessage
        );

        out.write(response.getBytes());
        out.flush();

        logger.info(String.format("Отправлен ответ: %d %s", statusCode, statusMessage));
    }

    public void stop() {
        isRunning = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            logger.log(Level.WARNING, "Ошибка при закрытии сервера", e);
        }
        threadPool.shutdown();
        logger.info(serverName + " остановлен");
    }
}