
package ma.emsi.aichatbotservice.discord;

import jakarta.annotation.PreDestroy;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "discord.bot.enabled", havingValue = "true", matchIfMissing = true)
public class DiscordBotConfig {

    private final JDA jda;

    public DiscordBotConfig(
            @Value("${discord.bot.token}") String token,
            @Value("${discord.bot.allowed-guild-id}") long guildId,
            @Value("${discord.bot.allowed-user-id}") long userId) {

        try {
            this.jda = JDABuilder.createDefault(token)
                    .enableIntents(GatewayIntent.MESSAGE_CONTENT)
                    .addEventListeners(
                            new DiscordBotListener(
                                    guildId,
                                    userId
                            )
                    )
                    .build();

            System.out.println("Discord Bot : connexion initialisée");

        } catch (Exception e) {
            throw new IllegalStateException("Impossible de démarrer le bot Discord");
        }
    }

    @PreDestroy
    public void shutdown() {
        if (jda != null) {
            jda.shutdown();
        }
    }
}
