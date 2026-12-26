package ma.emsi.mcpserverservice.config;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import ma.emsi.mcpserverservice.tools.BankingTools;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import org.springframework.web.client.RestClient;
import static ma.emsi.mcpserverservice.security.TelegramSecurity.DELEGATE;
import java.util.Map;
import java.util.function.BiFunction;

@Configuration(proxyBeanMethods = false)
public class McpToolsConfig {

    @Bean
    WebMvcStatelessServerTransport webMvcStatelessServerTransport(
            @Qualifier("mcpServerJsonMapper") JsonMapper mapper,
            @Value("${spring.ai.mcp.server.streamable-http.mcp-endpoint:/mcp}") String endpoint) {
        return WebMvcStatelessServerTransport.builder()
                .jsonMapper(new JacksonMcpJsonMapper(mapper))
                .messageEndpoint(endpoint)
                .contextExtractor(request -> request.principal()
                        .filter(principal -> principal instanceof JwtAuthenticationToken jwt && jwt.isAuthenticated())
                        .map(principal -> McpTransportContext.create(Map.of(BankingTools.AUTHENTICATION_CONTEXT_KEY, principal,
                                "telegramProof", request.headers().firstHeader("X-Telegram-Proof") == null ? "" : request.headers().firstHeader("X-Telegram-Proof"))))
                        .orElse(McpTransportContext.EMPTY))
                .build();
    }

    @Bean
    List<SyncToolSpecification> bankingToolSpecifications(BankingTools tools,
            @Value("${TELEGRAM_CREDIT_URL:http://localhost:8083}") String creditUrl) {
        RestClient credit = RestClient.builder().baseUrl(creditUrl).build();
        Map<String, Object> customerId = Map.of("customerId", Map.of("type", "integer", "minimum", 1));
        Map<String, Object> accountId = Map.of("accountId", Map.of("type", "string", "pattern", "^[A-Za-z0-9_-]{1,128}$"));
        return List.of(
                tool("createTelegramCredit", "Dépôt et consultation des demandes de crédit du client associé par conversation Telegram signée", Map.of(),
                        (context, args) -> telegramCredit(context, credit)),
                tool("getAllCustomers", "Liste des clients bancaires (conseiller)", Map.of(),
                        (context, args) -> tools.getAllCustomers(context)),
                tool("getCustomerById", "Consulter un client autorisé", customerId,
                        (context, args) -> tools.getCustomerById(context, customerId(args))),
                tool("getAllAccounts", "Liste des comptes bancaires (conseiller)", Map.of(),
                        (context, args) -> tools.getAllAccounts(context)),
                tool("getAccountsByCustomerId", "Consulter les comptes d'un client autorisé", customerId,
                        (context, args) -> tools.getAccountsByCustomerId(context, customerId(args))),
                tool("getAccountDetails", "Consulter les détails d'un compte autorisé", accountId,
                        (context, args) -> tools.getAccountDetails(context, accountId(args))),
                tool("getMyCustomerProfile", "Consulter mon profil bancaire", Map.of(),
                        (context, args) -> tools.getMyCustomerProfile(context)),
                tool("getMyAccounts", "Consulter mes comptes bancaires", Map.of(),
                        (context, args) -> tools.getMyAccounts(context)));
    }

    private String telegramCredit(McpTransportContext context, RestClient credit) {
        if (!(context.get(BankingTools.AUTHENTICATION_CONTEXT_KEY) instanceof JwtAuthenticationToken service)
                || !service.isAuthenticated()
                || service.getAuthorities().stream().noneMatch(a -> DELEGATE.equals(a.getAuthority()))
                || !(context.get("telegramProof") instanceof String proof)
                || !proof.matches("[a-zA-Z0-9_-]{1,550}\\.[0-9a-f]{64}")) {
            throw new AccessDeniedException("Delegation required");
        }
        String reply = credit.post().uri("/internal/telegram/credit")
                .headers(h -> h.setBearerAuth(service.getToken().getTokenValue()))
                .header("X-Telegram-Proof", proof)
                .retrieve().body(String.class);
        if (reply == null || reply.contains(service.getToken().getTokenValue()) || reply.contains(proof)) {
            throw new IllegalStateException("Invalid credit response");
        }
        return reply;
    }

    private SyncToolSpecification tool(String name, String description, Map<String, Object> properties,
            BiFunction<McpTransportContext, Map<String, Object>, String> action) {
        Tool tool = Tool.builder().name(name).description(description)
                .inputSchema(Map.of("type", "object", "properties", properties,
                        "required", List.copyOf(properties.keySet()), "additionalProperties", false))
                .build();
        return SyncToolSpecification.builder().tool(tool).callHandler((context, request) -> {
            Map<String, Object> args = request.arguments() == null ? Map.of() : request.arguments();
            if (!args.keySet().equals(properties.keySet())) {
                return error("Arguments non autorisés.");
            }
            try {
                return CallToolResult.builder().addTextContent(action.apply(context, args)).isError(false).build();
            } catch (AccessDeniedException exception) {
                return error("Accès bancaire refusé.");
            } catch (IllegalArgumentException exception) {
                return error("Arguments non valides.");
            } catch (RuntimeException exception) {
                return error("Service bancaire indisponible.");
            }
        }).build();
    }

    private Long customerId(Map<String, Object> args) {
        if (args.get("customerId") instanceof Number number) {
            long id = Long.parseLong(number.toString());
            if (id > 0) {
                return id;
            }
        }
        throw new IllegalArgumentException("Invalid customer ID");
    }

    private String accountId(Map<String, Object> args) {
        if (args.get("accountId") instanceof String id && id.matches("[A-Za-z0-9_-]{1,128}")) {
            return id;
        }
        throw new IllegalArgumentException("Invalid account ID");
    }

    private CallToolResult error(String message) {
        return CallToolResult.builder().addTextContent(message).isError(true).build();
    }
}
