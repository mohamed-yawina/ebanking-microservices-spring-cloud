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
