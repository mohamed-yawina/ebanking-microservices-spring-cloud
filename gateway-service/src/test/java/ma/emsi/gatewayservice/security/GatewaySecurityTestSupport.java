package ma.emsi.gatewayservice.security;

import ma.emsi.gatewayservice.GatewayServiceApplication;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

@SpringBootTest(classes = GatewayServiceApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "server.port=0",
                "spring.config.location=optional:classpath:/gateway-security-test.properties",
                "spring.cloud.config.enabled=false",
                "spring.cloud.config.import-check.enabled=false",
                "spring.cloud.discovery.enabled=false",
                "eureka.client.enabled=false",
                "spring.cloud.service-registry.auto-registration.enabled=false"
        })
@TestPropertySource(locations = "file:../ebanking-config-repo/gateway-service.properties")
abstract class GatewaySecurityTestSupport {

    @LocalServerPort
    private int port;

    protected WebTestClient client;

    @BeforeEach
    void createClient() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
    }

    protected static DisposableServer startUpstream() {
        return HttpServer.create().host("127.0.0.1").port(0)
                .handle((request, response) -> response
                        .header("X-Test-Original-Authorization", Boolean.toString(
                                "Bearer client-token".equals(request.requestHeaders().get("Authorization"))))
                        .header("X-Test-Spoofed-Identity", Boolean.toString(
                                request.requestHeaders().contains("X-User-Id")
                                        || request.requestHeaders().contains("X-Roles")
                                        || request.requestHeaders().contains("X-Forwarded-User")
                                        || request.requestHeaders().contains("X-Customer-Id")
                                        || request.requestHeaders().contains("X-Advisor-Subject")
                                        || request.requestHeaders().contains("X-Submission-Channel")
                                        || request.requestHeaders().contains("X-Channel")))
                        .sendString(Mono.just("upstream")))
                .bindNow();
    }

    protected static void registerUpstream(DynamicPropertyRegistry registry, DisposableServer upstream) {
        String uri = "http://127.0.0.1:" + upstream.port();
        // Spring binds a route list from one property source, so override whole route entries.
        registerRoute(registry, 0, "customer-route", "/customers/**", uri);
        registerRoute(registry, 1, "ebank-route", "/accounts/**", uri);
        registerRoute(registry, 2, "ai-chatbot-route", "/chat/**", uri);
        registerRoute(registry, 3, "credit-route", "/credits,/credits/**", uri);
        registerRoute(registry, 4, "analytics-route", "/analytics/accounts/{id}", uri);
    }

    private static void registerRoute(DynamicPropertyRegistry registry, int index, String id, String path, String uri) {
        String prefix = "spring.cloud.gateway.server.webflux.routes[" + index + "]";
        registry.add(prefix + ".id", () -> id);
        registry.add(prefix + ".predicates[0]", () -> "Path=" + path);
        registry.add(prefix + ".uri", () -> uri);
    }
}
