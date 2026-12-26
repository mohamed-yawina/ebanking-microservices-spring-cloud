package ma.emsi.aichatbotservice.services;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

@Service
public class AiChatService {

    private static final Set<String> COMMON_TOOLS = Set.of("getCustomerById", "getAccountDetails", "getAccountsByCustomerId");
    private static final Set<String> ADVISOR_TOOLS = Set.of("getAllCustomers", "getAllAccounts");
    private static final Set<String> CLIENT_TOOLS = Set.of("getMyCustomerProfile", "getMyAccounts");
    private static final Pattern JWT_PATTERN = Pattern.compile("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");
    private static final String TOOL_FAILURE = "Consultation bancaire refusée ou indisponible.";
    private static final String TOOL_FAILURE_JSON = "{\"error\":\"" + TOOL_FAILURE + "\"}";

    private final ChatClient chatClient;
    private final AuthenticatedMcpClientFactory mcpClientFactory;
    private final McpJsonMapper mapper = new JacksonMcpJsonMapper(JsonMapper.builder().build());

    public AiChatService(ChatClient.Builder builder, AuthenticatedMcpClientFactory mcpClientFactory) {
        this.mcpClientFactory = mcpClientFactory;
        this.chatClient = builder.defaultSystem("""
                Tu es un assistant bancaire E-Banking.
                Réponds en français. Utilise uniquement les outils disponibles pour obtenir les données bancaires.
                N'invente jamais de clients, de comptes, de soldes ou de permissions.
                Ne demande jamais de mots de passe ou de tokens.
                Ne réalise aucune transaction et ne traite aucune demande de crédit.
                """).build();
    }

    public String ask(String message, JwtAuthenticationToken authentication) {
        boolean client = hasRole(authentication, "ROLE_CLIENT");
        boolean advisor = hasRole(authentication, "ROLE_ADVISOR");
        if (!client && !advisor) {
            throw new AccessDeniedException("Identité bancaire vérifiée requise");
        }
        String token = authentication.getToken().getTokenValue();
        if (containsCredential(message, token)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ne transmettez pas de jeton dans un message");
        }

        AtomicBoolean toolFailed = new AtomicBoolean();
        // This client and its callbacks belong exclusively to this authenticated request.
        try (McpSyncClient mcp = mcpClientFactory.open(authentication)) {
            mcp.initialize();
            List<ToolCallback> callbacks = new ArrayList<>();
            for (Tool tool : mcp.listTools().tools()) {
                if (COMMON_TOOLS.contains(tool.name()) || (advisor && ADVISOR_TOOLS.contains(tool.name()))
                        || (client && CLIENT_TOOLS.contains(tool.name()))) {
                    String schema = mapper.writeValueAsString(tool.inputSchema());
                    if (containsCredential(tool.description(), token) || containsCredential(schema, token)) {
                        throw new IllegalStateException("Invalid MCP tool definition");
                    }
                    ToolDefinition definition = ToolDefinition.builder().name(tool.name())
                            .description(tool.description()).inputSchema(schema).build();
                    callbacks.add(new RequestToolCallback(mcp, definition, mapper, token, toolFailed));
                }
            }
            if (callbacks.isEmpty()) {
                throw new IllegalStateException("No authorized MCP tools");
            }
            String answer = chatClient.prompt().user(message).toolCallbacks(callbacks).call().content();
            if (toolFailed.get() || containsCredential(answer, token)) {
                return TOOL_FAILURE;
            }
            return answer == null || answer.isBlank() ? "Aucune réponse disponible." : answer;
        } catch (IOException | RuntimeException exception) {
            // Never surface transport/model exceptions: their messages may contain request data.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Assistant bancaire indisponible");
        }
    }

    private boolean hasRole(JwtAuthenticationToken authentication, String role) {
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(authority -> role.equals(authority.getAuthority()));
    }

    private static boolean containsCredential(String value, String token) {
        return value != null && (value.contains(token) || JWT_PATTERN.matcher(value).find());
    }

    private static final class RequestToolCallback implements ToolCallback {

        private final McpSyncClient client;
        private final ToolDefinition definition;
        private final McpJsonMapper mapper;
        private final String token;
        private final AtomicBoolean failed;

        private RequestToolCallback(McpSyncClient client, ToolDefinition definition, McpJsonMapper mapper,
                String token, AtomicBoolean failed) {
            this.client = client;
            this.definition = definition;
            this.mapper = mapper;
            this.token = token;
            this.failed = failed;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        public String call(String arguments) {
            try {
                if (containsCredential(arguments, token)) {
                    return failure();
                }
                Map<String, Object> args = arguments == null || arguments.isBlank() ? Map.of()
                        : mapper.readValue(arguments, new TypeRef<Map<String, Object>>() {});
                if (args == null || containsCredential(mapper.writeValueAsString(args), token)) {
                    return failure();
                }
                CallToolResult result = client.callTool(new CallToolRequest(definition.name(), args));
                if (result == null || Boolean.TRUE.equals(result.isError()) || result.content() == null
                        || result.content().size() != 1 || !(result.content().get(0) instanceof TextContent text)
                        || text.text() == null || containsCredential(text.text(), token)) {
                    return failure();
                }
                return text.text();
            } catch (IOException | RuntimeException exception) {
                return failure();
            }
        }

        private String failure() {
            failed.set(true);
            // Gemini serializes function responses as JSON objects. Keep the generic denial
            // separate from the final user-facing text and never forward the remote error.
            return TOOL_FAILURE_JSON;
        }
    }
}
