package ma.emsi.statementservice.security;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Objects;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(
        type = ConditionalOnWebApplication.Type.SERVLET)
public class StatementSecurityConfig {

    @Bean
    SecurityFilterChain statementSecurityFilterChain(
            HttpSecurity http) throws Exception {

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setPrincipalClaimName(JwtClaimNames.SUB);

        converter.setJwtGrantedAuthoritiesConverter(
                new KeycloakRoleConverter());

        return http
                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(
                                new BearerTokenAuthenticationEntryPoint())
                        .accessDeniedHandler(
                                new BearerTokenAccessDeniedHandler()))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(
                                DispatcherType.ERROR).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/actuator/health").permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/statements/me").hasRole("CLIENT")

                        .requestMatchers(
                                HttpMethod.POST,
                                "/statements/generate").hasRole("ADVISOR")

                        .requestMatchers(
                                "/statements/me",
                                "/statements/generate").denyAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/statements/{id}",
                                "/statements/{id}/pdf").hasRole("CLIENT")

                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(converter)))
                .build();
    }

    @Bean
    OAuth2TokenValidator<Jwt> requiredJwtClaimsValidator() {

        return new DelegatingOAuth2TokenValidator<>(
                new JwtClaimValidator<Instant>(
                        JwtClaimNames.EXP, Objects::nonNull),

                new JwtClaimValidator<String>(
                        JwtClaimNames.SUB, StringUtils::hasText));
    }
}