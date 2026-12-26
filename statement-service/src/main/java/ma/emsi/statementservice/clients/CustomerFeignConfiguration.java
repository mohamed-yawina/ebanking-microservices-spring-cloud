package ma.emsi.statementservice.clients;

import feign.Logger;
import feign.Request;
import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Duration;

// Deliberately not component-scanned: this configuration belongs only to CustomerRestClient.
public class CustomerFeignConfiguration {
    @Bean
    RequestInterceptor customerBearerTokenInterceptor() {
        return template -> {
            if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt)
                    || !jwt.isAuthenticated()) {
                throw new AuthenticationCredentialsNotFoundException("Authenticated user JWT required for Customer Service");
            }
            template.removeHeader(HttpHeaders.AUTHORIZATION);
            template.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt.getToken().getTokenValue());
        };
    }

    @Bean
    Logger.Level customerFeignLoggerLevel() {
        return Logger.Level.NONE;
    }

    @Bean
    Request.Options customerFeignOptions() {
        return new Request.Options(Duration.ofSeconds(3), Duration.ofSeconds(5), false);
    }
}
