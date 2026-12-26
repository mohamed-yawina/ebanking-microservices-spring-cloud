package ma.emsi.mcpserverservice.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
public class TelegramSecurity {
    public static final String DELEGATE = "TELEGRAM_CREDIT_DELEGATE";

    @Bean
    @Order(1)
    SecurityFilterChain telegramChain(HttpSecurity http,
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String keys,
            @Value("${TELEGRAM_SERVICE_SUB:}") String subject) throws Exception {
        var decoder = NimbusJwtDecoder.withJwkSetUri(keys).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
                token -> eligible(token, subject) ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))));
        return http.securityMatcher(request -> "/mcp".equals(request.getRequestURI().substring(request.getContextPath().length()))
                        && request.getHeader("X-Telegram-Proof") != null)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(routes -> routes
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/mcp").hasAuthority(DELEGATE)
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.jwt(j -> j.decoder(decoder).jwtAuthenticationConverter(jwt ->
                        new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(DELEGATE))))))
                .build();
    }

    static boolean eligible(Jwt jwt, String subject) {
        return !subject.isBlank() && subject.equals(jwt.getSubject())
                && "ebanking-telegram-service".equals(jwt.getClaims().get("azp"))
                && List.of("ebanking-credit-delegation").equals(jwt.getAudience())
                && jwt.getExpiresAt() != null && jwt.getExpiresAt().isAfter(Instant.now())
                && jwt.getId() != null && !jwt.getId().isBlank()
                && jwt.getClaims().get("realm_access") instanceof Map<?, ?> realm
                && List.of(DELEGATE).equals(realm.get("roles"))
                && !jwt.hasClaim("resource_access");
    }
}
