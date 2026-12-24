package ma.emsi.aichatbotservice.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import ma.emsi.aichatbotservice.services.BankingChannelAccess;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class TelegramPollingService {

    private final RestClient restClient;
    private final TelegramBotService telegramBotService;
    private final ObjectMapper objectMapper;
    private final Long allowedUserId;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @org.springframework.beans.factory.annotation.Autowired
    private TelegramDelegate delegate;

    private volatile boolean running = true;
    private long offset = 0;

    public TelegramPollingService(
            @Value("${telegram.bot.token}") String token,
            @Value("${telegram.bot.allowed-user-id}") Long allowedUserId,
            TelegramBotService telegramBotService,
            ObjectMapper objectMapper) {
        this.restClient = RestClient.builder().baseUrl("https://api.telegram.org/bot" + token).build();
        this.allowedUserId = allowedUserId;
        this.telegramBotService = telegramBotService;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void start() {
        executor.submit(this::pollMessages);
    }

    private void pollMessages() {
        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                String response = restClient.get()
                        .uri(uriBuilder -> uriBuilder.path("/getUpdates")
                                .queryParam("offset", offset).queryParam("timeout", 20).build())
                        .retrieve().body(String.class);
                JsonNode updates = objectMapper.readTree(response).path("result");
                if (!updates.isArray()) {
                    continue;
                }
                for (JsonNode update : updates) {
                    offset = update.path("update_id").asLong() + 1;
                    handleMessage(update.path("message"));
                }
            } catch (Exception exception) {
                if (!running) {
                    break;
                }
                System.err.println("Erreur Telegram polling.");
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    void handleMessage(JsonNode message) {
        if (message.isMissingNode()) {
            return;
        }
        long userId = message.path("from").path("id").asLong();
        long chatId = message.path("chat").path("id").asLong();
        String text = message.path("text").asText("");
        if (userId != allowedUserId) {
            telegramBotService.sendMessage(chatId, "Accès non autorisé.");
            return;
        }
        if ("private".equals(message.path("chat").path("type").asText()) && userId == chatId && userId > 0
                && message.path("from").path("is_bot").isBoolean() && !message.path("from").path("is_bot").asBoolean()
                && !message.has("forward_origin") && !message.has("via_bot") && !message.has("sender_chat")
                && message.path("message_id").isIntegralNumber() && message.path("date").isIntegralNumber()
                && text.length() <= 96 && text.matches("/(lier |credit$|annuler$|confirmer |statut$|statut ).*|[0-9]+([.,][0-9]+)?")) {
            String answer = delegate.send(userId, message.path("message_id").asLong(), message.path("date").asLong(), text);
            telegramBotService.sendMessage(chatId, answer);
        } else if (!text.isBlank()) {
            // A Telegram allowlist entry cannot establish a banking identity.
            telegramBotService.sendMessage(chatId, BankingChannelAccess.IDENTITY_REQUIRED);
        }
    }

    @PreDestroy
    public void stop() {
        running = false;
        executor.shutdownNow();
    }
}
