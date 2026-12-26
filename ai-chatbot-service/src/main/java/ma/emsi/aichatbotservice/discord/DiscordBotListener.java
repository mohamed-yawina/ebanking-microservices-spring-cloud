package ma.emsi.aichatbotservice.discord;

import ma.emsi.aichatbotservice.services.BankingChannelAccess;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.jetbrains.annotations.NotNull;

public class DiscordBotListener extends ListenerAdapter {

    private final long allowedGuildId;
    private final long allowedUserId;

    public DiscordBotListener(long allowedGuildId, long allowedUserId) {
        this.allowedGuildId = allowedGuildId;
        this.allowedUserId = allowedUserId;
    }

    @Override
    public void onMessageReceived(@NotNull MessageReceivedEvent event) {
        if (event.getAuthor().isBot() || !event.isFromGuild()
                || event.getGuild().getIdLong() != allowedGuildId
                || event.getAuthor().getIdLong() != allowedUserId) {
            return;
        }

        String content = event.getMessage().getContentRaw();
        if (!content.startsWith("!bank ") || content.substring(6).isBlank()) {
            return;
        }

        // Discord authentication alone cannot authorize banking tools.
        event.getChannel().sendMessage(BankingChannelAccess.IDENTITY_REQUIRED).queue();
    }
}
