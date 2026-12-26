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
    void statusCommandsAreDelegatedFromPrivateChat() throws Exception {
        var bot = mock(TelegramBotService.class);
        var delegate = mock(TelegramDelegate.class);
        var mapper = new ObjectMapper();
        var polling = new TelegramPollingService("test-only", 42L, bot, mapper);

        org.springframework.test.util.ReflectionTestUtils
                .setField(polling, "delegate", delegate);

        try {
            var message = (com.fasterxml.jackson.databind.node.ObjectNode)
                    mapper.readTree("""
                    {"message_id":21,"date":100,
                    "from":{"id":42,"is_bot":false},
                    "chat":{"id":42,"type":"private"},
                    "text":"/statut"}
                    """);

            String command = "/statut CR-12345678-1234-1234-1234-123456789abc";

            when(delegate.send(42L, 21L, 100L, "/statut"))
                    .thenReturn("Vos demandes de credit");

            when(delegate.send(42L, 22L, 100L, command))
                    .thenReturn("Statut : ACCEPTEE");

            polling.handleMessage(message);

            message.put("message_id", 22);
            message.put("text", command);

            polling.handleMessage(message);

            verify(delegate).send(42L, 21L, 100L, "/statut");
            verify(delegate).send(42L, 22L, 100L, command);

            verify(bot).sendMessage(42L, "Vos demandes de credit");
            verify(bot).sendMessage(42L, "Statut : ACCEPTEE");

            verifyNoMoreInteractions(delegate, bot);

        } finally {
            polling.stop();
        }
    }

    @Test
    void statusCommandsRejectUntrustedMessages() throws Exception {
        var bot = mock(TelegramBotService.class);
        var delegate = mock(TelegramDelegate.class);
        var mapper = new ObjectMapper();
        var polling = new TelegramPollingService("test-only", 42L, bot, mapper);

        org.springframework.test.util.ReflectionTestUtils
                .setField(polling, "delegate", delegate);

        try {
            var message = (com.fasterxml.jackson.databind.node.ObjectNode)
                    mapper.readTree("""
                    {"message_id":21,"date":100,
                    "from":{"id":42,"is_bot":false},
                    "chat":{"id":42,"type":"private"},
                    "text":"/statut"}
                    """);

            for (String command : java.util.List.of(
                    "/statut",
                    "/statut CR-12345678-1234-1234-1234-123456789abc")) {

                message.put("text", command);

                message.withObject("/chat").put("type", "group");
                polling.handleMessage(message);
                message.withObject("/chat").put("type", "private");

                message.withObject("/from").put("is_bot", true);
                polling.handleMessage(message);
                message.withObject("/from").put("is_bot", false);

                message.put("forward_origin", "group");
                polling.handleMessage(message);
                message.remove("forward_origin");

                message.putObject("via_bot").put("id", 99);
                polling.handleMessage(message);
                message.remove("via_bot");

                message.putObject("sender_chat").put("id", 99);
                polling.handleMessage(message);
                message.remove("sender_chat");

                message.withObject("/from").put("id", 99);
                polling.handleMessage(message);
                message.withObject("/from").put("id", 42);

                message.withObject("/chat").put("id", 99);
                polling.handleMessage(message);
                message.withObject("/chat").put("id", 42);

                message.remove("message_id");
                polling.handleMessage(message);
                message.put("message_id", 21);

                message.remove("date");
                polling.handleMessage(message);
                message.put("date", 100);
            }

            message.put("text", "/statutXYZ");
            polling.handleMessage(message);

            verifyNoInteractions(delegate);

        } finally {
            polling.stop();
        }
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
