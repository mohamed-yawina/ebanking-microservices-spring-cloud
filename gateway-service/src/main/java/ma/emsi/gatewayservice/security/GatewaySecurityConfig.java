package ma.emsi.gatewayservice.security;

import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.oauth2.server.resource.web.access.server.BearerTokenServerAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.server.BearerTokenServerAuthenticationEntryPoint;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
public class GatewaySecurityConfig {

    private static final String[] COLLECTION_PATHS = {"/customers", "/accounts"};
    private static final String[] ITEM_PATHS = {"/customers/{id}", "/accounts/{id}"};
    private static final String[] ACCOUNT_DETAIL_PATHS = {
            "/accounts/customer/{customerId}", "/accounts/{id}/details"
    };

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        JwtAuthenticationConverter authenticationConverter = new JwtAuthenticationConverter();
        authenticationConverter.setPrincipalClaimName(JwtClaimNames.SUB);
        authenticationConverter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());

        return http
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .requestCache(ServerHttpSecurity.RequestCacheSpec::disable)
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(new BearerTokenServerAuthenticationEntryPoint())
                        .accessDeniedHandler(new BearerTokenServerAccessDeniedHandler()))
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .pathMatchers(HttpMethod.POST, "/statements/generate").hasRole("ADVISOR")
                .pathMatchers("/statements/generate").denyAll()
                .pathMatchers(HttpMethod.GET, "/statements/me").hasRole("CLIENT")
                .pathMatchers("/statements/me").denyAll()
                .pathMatchers(HttpMethod.GET, "/statements/{id}", "/statements/{id}/pdf").hasRole("CLIENT")
                .pathMatchers("/statements", "/statements/**").denyAll()
                        .pathMatchers(HttpMethod.GET, "/analytics/accounts/{id}", "/accounts/{id}/operations").hasRole("ADVISOR")
                        .pathMatchers(HttpMethod.POST, "/accounts/{id}/operations").hasAnyRole("CLIENT", "ADVISOR")
                        .pathMatchers(HttpMethod.GET, "/chat").hasAnyRole("CLIENT", "ADVISOR")
                        .pathMatchers(HttpMethod.GET, "/customers/me").hasRole("CLIENT")
                        .pathMatchers("/customers/me").denyAll()
                        .pathMatchers(HttpMethod.POST, "/credits/me/telegram").hasRole("CLIENT")
                        .pathMatchers(HttpMethod.DELETE, "/credits/me/telegram").hasRole("CLIENT")
                        .pathMatchers(HttpMethod.GET, "/credits/me").hasRole("CLIENT")
                        .pathMatchers("/credits/me").denyAll()
                        .pathMatchers(HttpMethod.POST, "/credits").hasRole("CLIENT")
                        .pathMatchers(HttpMethod.GET, "/credits").hasRole("ADVISOR")
                        .pathMatchers(HttpMethod.GET, "/credits/{reference}").hasAnyRole("CLIENT", "ADVISOR")
                        .pathMatchers(HttpMethod.PATCH, "/credits/{reference}/accept", "/credits/{reference}/refuse").hasRole("ADVISOR")
                        .pathMatchers(HttpMethod.GET, COLLECTION_PATHS).hasRole("ADVISOR")
                        .pathMatchers(HttpMethod.GET, ITEM_PATHS).hasAnyRole("CLIENT", "ADVISOR")
                        .pathMatchers(HttpMethod.GET, ACCOUNT_DETAIL_PATHS).hasAnyRole("CLIENT", "ADVISOR")
                        .pathMatchers(HttpMethod.POST, COLLECTION_PATHS).hasRole("ADVISOR")
                        .pathMatchers(HttpMethod.PUT, ITEM_PATHS).hasRole("ADVISOR")
                        .pathMatchers(HttpMethod.DELETE, ITEM_PATHS).hasRole("ADVISOR")
                        .anyExchange().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(
                        new ReactiveJwtAuthenticationConverterAdapter(authenticationConverter))))
                .build();
    }

    @Bean
    OAuth2TokenValidator<Jwt> requiredJwtClaimsValidator() {
        // Boot combines this validator with its issuer, audience and timestamp validators.
        return new DelegatingOAuth2TokenValidator<>(
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull),
                new JwtClaimValidator<String>(JwtClaimNames.SUB, StringUtils::hasText));
    }

    private UrlBasedCorsConfigurationSource corsConfigurationSource() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/customers/me", corsFor("GET"));
        source.registerCorsConfiguration("/credits/me/telegram", corsFor("POST", "DELETE"));
        source.registerCorsConfiguration("/credits/me", corsFor("GET"));
        source.registerCorsConfiguration("/credits", corsFor("GET", "POST"));
        source.registerCorsConfiguration("/credits/{reference}", corsFor("GET"));
        source.registerCorsConfiguration("/credits/{reference}/accept", corsFor("PATCH"));
        source.registerCorsConfiguration("/credits/{reference}/refuse", corsFor("PATCH"));
        source.registerCorsConfiguration("/analytics/accounts/{id}", corsFor("GET"));
        source.registerCorsConfiguration("/accounts/{id}/operations", corsFor("GET", "POST"));
        source.registerCorsConfiguration("/chat", corsFor("GET"));
        for (String path : COLLECTION_PATHS) {
            source.registerCorsConfiguration(path, corsFor("GET", "POST"));
        }
        for (String path : ITEM_PATHS) {
            source.registerCorsConfiguration(path, corsFor("GET", "PUT", "DELETE"));
        }
        for (String path : ACCOUNT_DETAIL_PATHS) {
            source.registerCorsConfiguration(path, corsFor("GET"));
        }
        source.registerCorsConfiguration("/actuator/health", corsFor("GET"));
        // Reject preflights for paths absent from the API allowlist.
        source.registerCorsConfiguration("/**", new CorsConfiguration());
        return source;
    }

    private CorsConfiguration corsFor(String... methods) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of("http://localhost:4200"));
        cors.setAllowedMethods(List.of(methods));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        cors.setAllowCredentials(false);
        return cors;
    }

    @Bean
    GlobalFilter removeUntrustedIdentityHeaders() {
        List<String> identityHeaders = List.of(
                "X-User", "X-User-Id", "X-Username", "X-Subject", "X-User-Sub",
                "X-Role", "X-Roles", "X-User-Roles", "X-Principal",
                "X-Authenticated-User", "X-Authenticated-Roles",
                "X-Forwarded-User", "X-Forwarded-Email", "X-Forwarded-Groups",
                "X-Customer-Id", "X-Advisor-Subject", "X-Submission-Channel", "X-Channel");

        // Downstream identity is carried by the original Bearer token.
        return (exchange, chain) -> chain.filter(exchange.mutate()
                .request(request -> request.headers(headers -> identityHeaders.forEach(headers::remove)))
                .build());
    }
}
