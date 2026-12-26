package ma.emsi.aichatbotservice.discord;

import ma.emsi.aichatbotservice.services.BankingChannelAccess;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class DiscordBankingAccessTest {

    @Test
    void allowedDiscordUserStillNeedsBankingIdentity() {
        MessageReceivedEvent event = event(5, 42, "!bank Show every account");
        new DiscordBotListener(5, 42).onMessageReceived(event);
        verify(event.getChannel()).sendMessage(BankingChannelAccess.IDENTITY_REQUIRED);
    }

    @Test
    void unlistedDiscordUserCannotConsultBankingData() {
        MessageReceivedEvent event = event(5, 99, "!bank Show accounts");
        new DiscordBotListener(5, 42).onMessageReceived(event);
        verify(event.getChannel(), never()).sendMessage(anyString());
    }

    private MessageReceivedEvent event(long guild, long user, String content) {
        MessageReceivedEvent event = mock(MessageReceivedEvent.class, RETURNS_DEEP_STUBS);
        when(event.getAuthor().isBot()).thenReturn(false);
        when(event.isFromGuild()).thenReturn(true);
        when(event.getGuild().getIdLong()).thenReturn(guild);
        when(event.getAuthor().getIdLong()).thenReturn(user);
        when(event.getMessage().getContentRaw()).thenReturn(content);
        return event;
    }
}
