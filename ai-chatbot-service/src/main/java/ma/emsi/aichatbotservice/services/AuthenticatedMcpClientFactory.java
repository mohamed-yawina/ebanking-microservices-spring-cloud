package ma.emsi.aichatbotservice.services;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.net.http.HttpClient;
import java.time.Duration;

@Component
public class AuthenticatedMcpClientFactory {

    private final String serverUrl;

    public AuthenticatedMcpClientFactory(@Value("${banking.mcp.url:http://localhost:8085}") String serverUrl) {
        this.serverUrl = serverUrl;
    }

    public McpSyncClient open(JwtAuthenticationToken authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authenticated banking identity required");
        }

        String bearerToken = authentication.getToken().getTokenValue();
        return connect(bearerToken, null);
    }

    public McpSyncClient telegram(String bearerToken, String proof) {
        if (bearerToken == null || bearerToken.isBlank() || proof == null || proof.isBlank()) {
            throw new AccessDeniedException("Delegation required");
        }
        return connect(bearerToken, proof);
    }

    private McpSyncClient connect(String bearerToken, String proof) {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport.builder(serverUrl)
                .endpoint("/mcp")
                .customizeClient(client -> client.followRedirects(HttpClient.Redirect.NEVER))
                .connectTimeout(Duration.ofSeconds(3))
                .openConnectionOnStartup(false)
                .resumableStreams(false)
                .httpRequestCustomizer((request, method, uri, body, context) -> {
                    request.setHeader("Authorization", "Bearer " + bearerToken);
                    if (proof != null) request.setHeader("X-Telegram-Proof", proof);
                })
                .build();

        return McpClient.sync(transport)
                .clientInfo(new McpSchema.Implementation("ebanking-ai-mcp-client", "1.0.0"))
                .initializationTimeout(Duration.ofSeconds(10))
                .requestTimeout(Duration.ofSeconds(30))
                .build();
    }
}
