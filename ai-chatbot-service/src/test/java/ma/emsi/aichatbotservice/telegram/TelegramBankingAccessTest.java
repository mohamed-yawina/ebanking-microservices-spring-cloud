package ma.emsi.aichatbotservice.telegram;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.emsi.aichatbotservice.services.BankingChannelAccess;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class TelegramBankingAccessTest {

    @Test
    void allowedTelegramUserStillNeedsBankingIdentity() throws Exception {
        TelegramBotService bot = mock(TelegramBotService.class);
        ObjectMapper mapper = new ObjectMapper();
        TelegramPollingService service = new TelegramPollingService("test-only", 42L, bot, mapper);
        try {
            service.handleMessage(mapper.readTree("""
                    {"from":{"id":42},"chat":{"id":7},"text":"Show all bank accounts"}
                    """));
            service.handleMessage(mapper.readTree("""
                    {"from":{"id":42},"chat":{"id":7},"text":"/start"}
                    """));
            verify(bot, times(2)).sendMessage(7L, BankingChannelAccess.IDENTITY_REQUIRED);
            verifyNoMoreInteractions(bot);
        } finally { service.stop(); }
    }

    @Test
    void onlyDirectPrivateHumanMessagesCanTriggerDelegation() throws Exception {
        var bot = mock(TelegramBotService.class);
        var delegate = mock(TelegramDelegate.class);
        var mapper = new ObjectMapper();
        var polling = new TelegramPollingService("test-only", 42L, bot, mapper);
        org.springframework.test.util.ReflectionTestUtils.setField(polling, "delegate", delegate);
        try {
            var message = mapper.readTree("""
                    {"message_id":21,"date":100,"from":{"id":42,"is_bot":false},
                    "chat":{"id":42,"type":"private"},"text":"/credit"}
                    """);
            var mutable = (com.fasterxml.jackson.databind.node.ObjectNode) message;
            mutable.put("forward_origin", "group");
            polling.handleMessage(message);
            mutable.remove("forward_origin");
            mutable.withObject("/chat").put("type", "group");
            polling.handleMessage(message);
            mutable.withObject("/chat").put("type", "private");
            mutable.withObject("/from").put("is_bot", true);
            polling.handleMessage(message);
            verifyNoInteractions(delegate);
            mutable.withObject("/from").put("is_bot", false);
            when(delegate.send(42L, 21L, 100L, "/credit")).thenReturn("Montant ?");
            polling.handleMessage(message);
            verify(delegate, only()).send(42L, 21L, 100L, "/credit");
            verify(bot).sendMessage(42L, "Montant ?");
        } finally { polling.stop(); }
    }

    @Test
    void unlistedTelegramUserIsRejected() throws Exception {
        TelegramBotService bot = mock(TelegramBotService.class);
        ObjectMapper mapper = new ObjectMapper();
        TelegramPollingService service = new TelegramPollingService("test-only", 42L, bot, mapper);
        try {
            service.handleMessage(mapper.readTree("""
                    {"from":{"id":99},"chat":{"id":8},"text":"Show accounts"}
                    """));
            verify(bot).sendMessage(eq(8L), anyString());
            verify(bot, never()).sendMessage(8L, BankingChannelAccess.IDENTITY_REQUIRED);
        } finally { service.stop(); }
    }
}
