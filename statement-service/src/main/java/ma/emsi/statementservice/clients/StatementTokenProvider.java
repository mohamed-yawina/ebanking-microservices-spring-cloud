package ma.emsi.statementservice.clients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

@Component
public class StatementTokenProvider {

    private final RestClient client;
    private final String tokenUrl;
    private final String clientSecret;

    private String accessToken;
    private Instant expiresAt = Instant.EPOCH;

    public StatementTokenProvider(
            @Value("${STATEMENT_TOKEN_URL:http://localhost:8180/realms/ebanking-realm/protocol/openid-connect/token}")
            String tokenUrl,
            @Value("${STATEMENT_KEYCLOAK_CLIENT_SECRET}")
            String clientSecret) {

        if (clientSecret.isBlank()) {
            throw new IllegalArgumentException(
                    "Statement client secret is required");
        }

        this.tokenUrl = tokenUrl;
        this.clientSecret = clientSecret;

        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);

        this.client = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public synchronized String getToken() {
        if (accessToken != null &&
                Instant.now().plusSeconds(30).isBefore(expiresAt)) {
            return accessToken;
        }

        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");

        Instant requestedAt = Instant.now();

        TokenResponse response;

        try {
            response = client.post()
                    .uri(tokenUrl)
                    .headers(headers -> headers.setBasicAuth(
                            "ebanking-statement-service",
                            clientSecret))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(TokenResponse.class);
        } catch (RuntimeException ex) {
            throw new IllegalStateException(
                    "Statement service authentication failed");
        }

        if (response == null ||
                response.accessToken() == null ||
                response.accessToken().isBlank() ||
                response.expiresIn() <= 30) {
            throw new IllegalStateException(
                    "Invalid statement token response");
        }

        accessToken = response.accessToken();
        expiresAt = requestedAt.plusSeconds(response.expiresIn());

        return accessToken;
    }

    public synchronized void invalidate(String rejectedToken) {
        if (rejectedToken.equals(accessToken)) {
            accessToken = null;
            expiresAt = Instant.EPOCH;
        }
    }

    public record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_in") long expiresIn
    ) {}
}