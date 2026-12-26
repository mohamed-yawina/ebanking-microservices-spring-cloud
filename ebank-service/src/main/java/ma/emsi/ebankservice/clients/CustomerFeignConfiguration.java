package ma.emsi.ebankservice.clients;

import feign.Logger;
import feign.Request;
import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Duration;

// Imported only by CustomerRestClient's Feign context; deliberately not component-scanned.
public class CustomerFeignConfiguration {

    @Bean
    RequestInterceptor customerBearerTokenInterceptor() {
        return template -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (!(authentication instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()) {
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
