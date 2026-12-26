package ma.emsi.aichatbotservice.telegram;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import ma.emsi.aichatbotservice.services.AuthenticatedMcpClientFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import static java.nio.charset.StandardCharsets.UTF_8;

@Service
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class TelegramDelegate {
    private final RestClient tokens;
    private final ObjectMapper mapper;
    private final AuthenticatedMcpClientFactory factory;
    private final String secret;
    private final String key;

    public TelegramDelegate(AuthenticatedMcpClientFactory factory, ObjectMapper mapper,
            @Value("${TELEGRAM_TOKEN_URL:http://localhost:8180/realms/ebanking-realm/protocol/openid-connect/token}") String url,
            @Value("${TELEGRAM_KEYCLOAK_CLIENT_SECRET:}") String secret, @Value("${TELEGRAM_PROOF_KEY:}") String key) {
        this.factory = factory;
        this.mapper = mapper;
        this.tokens = RestClient.builder().baseUrl(url).build();
        this.secret = secret;
        this.key = key;
    }

    public String send(long sender, long message, long date, String text) {
        try {
            if (secret.isBlank() || !key.matches("[a-f0-9]{64}")) throw new IllegalStateException();
            var form = new LinkedMultiValueMap<String, String>();
            form.add("grant_type", "client_credentials");
            String result = tokens.post().headers(h -> h.setBasicAuth("ebanking-telegram-service", secret))
                    .body(form).retrieve().body(String.class);
            String token = mapper.readTree(result).path("access_token").asText();
            // Only read the binding identifier here. MCP and Credit independently authenticate the token.
            var claims = mapper.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
            String id = claims.path("jti").asText("");
            if (id.isBlank()) throw new IllegalStateException();
            String event = date + ":" + sender + ":" + message + ":" + text;
            String data = Base64.getUrlEncoder().withoutPadding().encodeToString(event.getBytes(UTF_8));
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(HexFormat.of().parseHex(key), "HmacSHA256"));
            String proof = data + "." + HexFormat.of().formatHex(mac.doFinal((id + "." + data).getBytes(UTF_8)));
            try (var client = factory.telegram(token, proof)) {
                client.initialize();
                var reply = client.callTool(new CallToolRequest("createTelegramCredit", Map.of()));
                if (Boolean.FALSE.equals(reply.isError()) && reply.content().size() == 1
                        && reply.content().get(0) instanceof TextContent content
                        && !content.text().contains(token) && !content.text().contains(proof)) {
                    return content.text();
                }
            }
        } catch (Exception ignored) {
            // Never log transport failures containing credentials or pairing material.
        }
        return "Commande refusée ou service indisponible. Vérifiez votre association et votre historique dans Angular.";
    }
}
