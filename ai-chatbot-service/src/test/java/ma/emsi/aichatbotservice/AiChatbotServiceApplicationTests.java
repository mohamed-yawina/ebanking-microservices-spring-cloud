package ma.emsi.aichatbotservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.ai.chat.client.ChatClient;

@SpringBootTest(properties = {
        "spring.config.location=optional:classpath:/chatbot-context-test.properties",
        "spring.cloud.config.enabled=false",
        "spring.cloud.config.import-check.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.cloud.service-registry.auto-registration.enabled=false",
        "spring.ai.model.chat=none",
        "telegram.bot.enabled=false",
        "discord.bot.enabled=false",
        "spring.ai.google.genai.api-key=test-only-gemini",
        "telegram.bot.token=test-only-telegram",
        "discord.bot.token=test-only-discord",
        "KEYCLOAK_ISSUER_URI=http://localhost:65534/realms/test",
        "KEYCLOAK_JWK_SET_URI=http://localhost:65534/realms/test/protocol/openid-connect/certs",
        "banking.mcp.url=http://localhost:65534"
})
@TestPropertySource(locations = "file:../ebanking-config-repo/ai-chatbot-service.properties")
class AiChatbotServiceApplicationTests {

    @MockitoBean
    private ChatClient.Builder chatClientBuilder;

    @MockitoBean
    private ma.emsi.aichatbotservice.services.AiChatService aiChatService;

    @Test
    void contextLoads() {
    }
}