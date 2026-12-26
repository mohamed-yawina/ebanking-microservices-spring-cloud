package ma.emsi.ebankservice.security;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Test-only local HTTP destinations; no Keycloak accounts or real tokens are used. */
final class CustomerHttpStub implements AutoCloseable {

    enum Mode { NORMAL, FORBIDDEN, UNAUTHORIZED, UNAVAILABLE, CONNECTION_FAILURE, REDIRECT, INVALID_RESPONSE }

    private final HttpServer customer;
    private final HttpServer probe;
    final AtomicInteger customerCalls = new AtomicInteger();
    final AtomicInteger probeCalls = new AtomicInteger();
    final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    final AtomicReference<String> lastPath = new AtomicReference<>();
    final AtomicReference<String> probeAuthorization = new AtomicReference<>();
    volatile Mode mode = Mode.NORMAL;

    CustomerHttpStub() {
        try {
            probe = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            probe.createContext("/", exchange -> {
                probeCalls.incrementAndGet();
                probeAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                respond(exchange, 200, "probe", "text/plain");
            });
            probe.start();
            customer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            customer.createContext("/", this::handleCustomer);
            customer.start();
        } catch (IOException e) {
            throw new IllegalStateException("Could not start local HTTP fixtures", e);
        }
    }

    String customerUrl() {
        return "http://127.0.0.1:" + customer.getAddress().getPort();
    }

    String probeUrl() {
        return "http://127.0.0.1:" + probe.getAddress().getPort();
    }

    void reset() {
        mode = Mode.NORMAL;
        customerCalls.set(0);
        probeCalls.set(0);
        lastAuthorization.set(null);
        lastPath.set(null);
        probeAuthorization.set(null);
    }

    private void handleCustomer(HttpExchange exchange) throws IOException {
        customerCalls.incrementAndGet();
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        String path = exchange.getRequestURI().getPath();
        lastAuthorization.set(authorization);
        lastPath.set(path);

        if (mode == Mode.CONNECTION_FAILURE) {
            exchange.close();
            return;
        }
        if (mode == Mode.REDIRECT) {
            exchange.getResponseHeaders().set("Location", probeUrl() + "/probe");
            respond(exchange, 302, "", "text/plain");
            return;
        }
        if (mode == Mode.INVALID_RESPONSE) {
            respond(exchange, 200, "{\"name\":\"missing id\"}", "application/json");
            return;
        }
        if (mode == Mode.UNAVAILABLE) {
            respond(exchange, 503, "", "application/json");
            return;
        }
        if (mode == Mode.UNAUTHORIZED || authorization == null) {
            respond(exchange, 401, "", "application/json");
            return;
        }
        if (mode == Mode.FORBIDDEN || "Bearer unlinked-token".equals(authorization)) {
            respond(exchange, 403, "", "application/json");
            return;
        }

        if ("/customers/me".equals(path)) {
            long id = "Bearer other-token".equals(authorization) ? 2 : 1;
            respondCustomer(exchange, id);
        } else if (path.startsWith("/customers/") && "Bearer advisor-token".equals(authorization)) {
            respondCustomer(exchange, Long.parseLong(path.substring("/customers/".length())));
        } else {
            respond(exchange, 403, "", "application/json");
        }
    }

    private void respondCustomer(HttpExchange exchange, long id) throws IOException {
        respond(exchange, 200, "{\"id\":" + id + ",\"name\":\"Test Customer " + id
                + "\",\"email\":\"customer@example.test\"}", "application/json");
    }

    private void respond(HttpExchange exchange, int status, String body, String contentType) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    @Override
    public void close() {
        customer.stop(0);
        probe.stop(0);
    }
}
