package ma.emsi.statementservice.clients;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class StatementClientTest {

    private HttpServer server;
    private String baseUrl;

    private StatementTokenProvider provider;
    private EbankStatementClient client;

    private final AtomicInteger tokenCalls = new AtomicInteger();
    private final AtomicInteger ebankCalls = new AtomicInteger();

    private volatile int tokenStatus = 200;
    private volatile long expiresIn = 300;
    private volatile int ebankStatus = 200;
    private volatile boolean rejectFirst = false;
    private volatile String authorization;
    private volatile String tokenAuthorization;
    private volatile String tokenForm;
    private volatile String query;

    private volatile String operations = """
        [{
            "ledgerSequence": 1,
            "accountId": "account-1",
            "customerId": 1,
            "operationId": "bc78dc5e-399c-44c8-96dd-6cf94aa00eb6",
            "direction": "CREDIT",
            "amount": 500.00,
            "bookedAt": "2026-12-24T11:00:00Z",
            "previousBalance": 1000.00,
            "resultingBalance": 1500.00
        }]
        """;

    @BeforeEach
    void setup() throws IOException {

        server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0), 0);

        server.createContext("/token", exchange -> {
            int count = tokenCalls.incrementAndGet();

            tokenAuthorization = exchange.getRequestHeaders()
                    .getFirst("Authorization");

            tokenForm = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8);

            if (tokenStatus != 200) {
                respond(exchange, tokenStatus, "{}");
                return;
            }

            respond(exchange, 200,
                    "{\"access_token\":\"token-" + count +
                    "\",\"expires_in\":" + expiresIn + "}");
        });

        server.createContext(
                "/internal/statements/operations", exchange -> {

            int count = ebankCalls.incrementAndGet();

            authorization = exchange.getRequestHeaders()
                    .getFirst("Authorization");

            query = exchange.getRequestURI().getQuery();

            if (rejectFirst && count == 1) {
                respond(exchange, 401, "{}");
                return;
            }

            respond(exchange, ebankStatus,
                    ebankStatus == 200 ? operations : "{}");
        });

        server.start();

        baseUrl = "http://127.0.0.1:" +
                server.getAddress().getPort();

        provider = new StatementTokenProvider(
                baseUrl + "/token", "test-secret");

        client = new EbankStatementClient(provider, baseUrl);
    }

    @AfterEach
    void cleanup() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static void respond(
            HttpExchange exchange, int status, String body)
            throws IOException {

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type", "application/json");

        exchange.sendResponseHeaders(status, bytes.length);

        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        } finally {
            exchange.close();
        }
    }

    @Test
    void obtainsToken() {
        assertEquals("token-1", provider.getToken());
        assertEquals(1, tokenCalls.get());
    }

    @Test
    void usesClientCredentials() {
        provider.getToken();

        String expected = "Basic " +
                Base64.getEncoder().encodeToString(
                        "ebanking-statement-service:test-secret"
                                .getBytes(StandardCharsets.UTF_8));

        assertEquals(expected, tokenAuthorization);
        assertEquals("grant_type=client_credentials", tokenForm);
    }

    @Test
    void cachesToken() {
        assertEquals(provider.getToken(), provider.getToken());
        assertEquals(1, tokenCalls.get());
    }

    @Test
    void renewsInvalidatedToken() {
        String first = provider.getToken();

        provider.invalidate(first);

        assertEquals("token-2", provider.getToken());
        assertEquals(2, tokenCalls.get());
    }

    @Test
    void ignoresInvalidationOfOlderToken() {
        String first = provider.getToken();
        provider.invalidate(first);

        String second = provider.getToken();
        provider.invalidate(first);

        assertEquals(second, provider.getToken());
        assertEquals(2, tokenCalls.get());
    }

    @Test
    void rejectsBlankSecret() {
        assertThrows(IllegalArgumentException.class,
                () -> new StatementTokenProvider(
                        baseUrl + "/token", " "));
    }

    @Test
    void rejectsShortTokenLifetime() {
        expiresIn = 10;

        assertThrows(IllegalStateException.class,
                provider::getToken);
    }

    @Test
    void rejectsAuthenticationFailure() {
        tokenStatus = 401;

        var error = assertThrows(
                IllegalStateException.class,
                provider::getToken);

        assertEquals(
                "Statement service authentication failed",
                error.getMessage());

        assertFalse(error.getMessage().contains("test-secret"));
    }

    @Test
    void readsOperations() {
        var result = client.readPage(
                YearMonth.of(2026, 12), 0);

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).ledgerSequence());
        assertEquals(Long.valueOf(1), result.get(0).customerId());
        assertEquals("CREDIT", result.get(0).direction());

        assertEquals(0, new BigDecimal("500")
                .compareTo(result.get(0).amount()));

        assertEquals(0, new BigDecimal("1500")
                .compareTo(result.get(0).resultingBalance()));

        assertEquals("Bearer token-1", authorization);
    }

    @Test
    void sendsPaginationParameters() {
        operations = "[]";

        client.readPage(YearMonth.of(2026, 12), 42);

        assertTrue(query.contains("month=2026-12"));
        assertTrue(query.contains("after=42"));
        assertTrue(query.contains("limit=500"));
    }

    @Test
    void acceptsEmptyPage() {
        operations = "[]";

        assertTrue(client.readPage(
                YearMonth.of(2026, 12), 0).isEmpty());
    }

    @Test
    void retriesOnceAfterUnauthorized() {
        rejectFirst = true;

        assertEquals(1, client.readPage(
                YearMonth.of(2026, 12), 0).size());

        assertEquals(2, tokenCalls.get());
        assertEquals(2, ebankCalls.get());
        assertEquals("Bearer token-2", authorization);
    }

    @Test
    void stopsAfterSecondUnauthorized() {
        ebankStatus = 401;

        assertThrows(
                org.springframework.web.client.HttpClientErrorException.class,
                () -> client.readPage(
                        YearMonth.of(2026, 12), 0));

        assertEquals(2, tokenCalls.get());
        assertEquals(2, ebankCalls.get());
    }

    @Test
    void doesNotRetryForbidden() {
        ebankStatus = 403;

        assertThrows(
                org.springframework.web.client.HttpClientErrorException.class,
                () -> client.readPage(
                        YearMonth.of(2026, 12), 0));

        assertEquals(1, tokenCalls.get());
        assertEquals(1, ebankCalls.get());
    }

    @Test
    void rejectsInvalidSequence() {
        assertThrows(IllegalStateException.class,
                () -> client.readPage(
                        YearMonth.of(2026, 12), 1));
    }

    @Test
    void rejectsNegativeCursor() {
        assertThrows(IllegalArgumentException.class,
                () -> client.readPage(
                        YearMonth.of(2026, 12), -1));

        assertEquals(0, tokenCalls.get());
    }

    @Test
    void rejectsNullMonth() {
        assertThrows(IllegalArgumentException.class,
                () -> client.readPage(null, 0));

        assertEquals(0, tokenCalls.get());
    }

    @Test
    void rejectsOversizedPage() {
        operations = "[" +
                String.join(",", java.util.Collections.nCopies(
                        501, "{\"ledgerSequence\":1}")) + "]";

        assertThrows(IllegalStateException.class,
                () -> client.readPage(
                        YearMonth.of(2026, 12), 0));
    }

    @Test
    void rejectsNullOperation() {
        operations = "[null]";

        assertThrows(IllegalStateException.class,
                () -> client.readPage(
                        YearMonth.of(2026, 12), 0));
    }

    @Test
    void propagatesServerFailure() {
        ebankStatus = 503;

        assertThrows(
                org.springframework.web.client.HttpServerErrorException.class,
                () -> client.readPage(
                        YearMonth.of(2026, 12), 0));

        assertEquals(1, ebankCalls.get());
    }
}