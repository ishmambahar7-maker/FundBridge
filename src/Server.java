import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/**
 * Java's built-in web server. It serves the pages in the web folder and sends every
 * /api/... request to ApiHandler. JavaScript only shows data and sends clicks.
 */
public class Server implements HttpHandler {
    public static final String WEB_FOLDER = "web";

    private HttpServer server;
    private ApiHandler api;

    public Server(ApiHandler api) {
        this.api = api;
    }

    /** Starts on the first free port from startPort upwards (on this computer only) and returns the port used. */
    public int start(int startPort) throws IOException {
        return start("localhost", startPort, 10);
    }

    /**
     * Starts on host, trying up to tries ports from startPort upwards, and returns the port used.
     * Locally host is "localhost"; on a hosting service such as Render it is "0.0.0.0" so the outside world can reach it.
     */
    public int start(String host, int startPort, int tries) throws IOException {
        IOException last = null;
        for (int port = startPort; port < startPort + tries; port++) {
            try {
                server = HttpServer.create(new InetSocketAddress(host, port), 0);
                server.createContext("/", this);   // this object handles every request (see handle below)
                // A pool of threads so a slow AI call (up to ~10 s) never freezes other clicks.
                // It runs requests; it does not store any of our objects.
                server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
                server.start();
                return port;
            } catch (IOException e) {
                last = e;   // port in use: try the next one
            }
        }
        throw last;
    }

    /** Every request from the browser arrives here (the one method of the HttpHandler interface). */
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if (path.indexOf("/api/") == 0) {
                handleApi(exchange, path.substring(5));
            } else {
                handleFile(exchange, path);
            }
        } catch (IOException e) {
            // the browser closed the connection (page changed or reloaded): nothing to answer
            System.out.println("Connection closed by the browser: " + e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            send(exchange, 500, "text/plain; charset=utf-8", "Server error: " + e.getMessage());
        } finally {
            exchange.close();
        }
    }

    /** POST /api/<name> with a form body; the login token comes in the X-Token header. */
    private void handleApi(HttpExchange exchange, String name) throws IOException {
        InputStream in = exchange.getRequestBody();
        String body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        String query = exchange.getRequestURI().getRawQuery();
        if (body.isEmpty() && query != null) body = query;

        Params params = Params.fromForm(body);
        String token = exchange.getRequestHeaders().getFirst("X-Token");
        String reply = api.handle(name, params, token);
        send(exchange, 200, "application/json; charset=utf-8", reply);
    }

    /** Sends index.html, style.css or app.js from the web folder. */
    private void handleFile(HttpExchange exchange, String path) throws IOException {
        if (path.equals("/") || path.isEmpty()) path = "/index.html";
        if (path.indexOf("..") >= 0) {   // never serve files outside the web folder
            send(exchange, 403, "text/plain", "Forbidden");
            return;
        }
        File file = new File(WEB_FOLDER + path);
        if (!file.exists() || file.isDirectory()) {
            send(exchange, 404, "text/plain", "Not found: " + path);
            return;
        }
        byte[] bytes;
        try (FileInputStream fin = new FileInputStream(file)) {
            bytes = fin.readAllBytes();
        }
        exchange.getResponseHeaders().set("Content-Type", contentType(path));
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, bytes.length);
        OutputStream out = exchange.getResponseBody();
        out.write(bytes);
        out.close();
    }

    private String contentType(String path) {
        if (path.endsWith(".html")) return "text/html; charset=utf-8";
        if (path.endsWith(".css")) return "text/css; charset=utf-8";
        if (path.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (path.endsWith(".svg")) return "image/svg+xml";
        if (path.endsWith(".png")) return "image/png";
        return "application/octet-stream";
    }

    private void send(HttpExchange exchange, int code, String type, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(code, bytes.length);
        OutputStream out = exchange.getResponseBody();
        out.write(bytes);
        out.close();
    }
}
