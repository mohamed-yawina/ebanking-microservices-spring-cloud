package ma.emsi.mcpserverservice.tools;

import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.regex.Pattern;

@Service
public class BankingTools {

    public static final String AUTHENTICATION_CONTEXT_KEY = "bankingAuthentication";
    private static final Pattern JWT_PATTERN = Pattern.compile("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");

    private final RestClient restClient;

    public BankingTools(@Value("${banking.gateway.url:http://localhost:8080}") String gatewayUrl) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder().baseUrl(gatewayUrl).requestFactory(factory).build();
    }

    public String getAllCustomers(McpTransportContext context) {
        return get(requireRole(context, "ROLE_ADVISOR"), "/customers");
    }

    public String getCustomerById(McpTransportContext context, Long customerId) {
        JwtAuthenticationToken authentication = requireRole(context, "ROLE_CLIENT", "ROLE_ADVISOR");
        verifyCustomerId(authentication, customerId);
        return get(authentication, "/customers/{id}", customerId);
    }

    public String getAllAccounts(McpTransportContext context) {
        return get(requireRole(context, "ROLE_ADVISOR"), "/accounts");
    }

    public String getAccountsByCustomerId(McpTransportContext context, Long customerId) {
        JwtAuthenticationToken authentication = requireRole(context, "ROLE_CLIENT", "ROLE_ADVISOR");
        verifyCustomerId(authentication, customerId);
        return get(authentication, "/accounts/customer/{id}", customerId);
    }

    public String getAccountDetails(McpTransportContext context, String accountId) {
        return get(requireRole(context, "ROLE_CLIENT", "ROLE_ADVISOR"), "/accounts/{id}/details", accountId);
    }

    public String getMyCustomerProfile(McpTransportContext context) {
        return get(requireRole(context, "ROLE_CLIENT"), "/customers/me");
    }

    public String getMyAccounts(McpTransportContext context) {
        JwtAuthenticationToken authentication = requireRole(context, "ROLE_CLIENT");
        return get(authentication, "/accounts/customer/{id}", currentCustomerId(authentication));
    }

    private void verifyCustomerId(JwtAuthenticationToken authentication, Long customerId) {
        boolean advisor = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADVISOR".equals(authority.getAuthority()));
        if (!advisor && !currentCustomerId(authentication).equals(customerId)) {
            throw new AccessDeniedException("Banking tool access denied");
        }
    }

    private Long currentCustomerId(JwtAuthenticationToken authentication) {
        CustomerId customer = request(authentication, "/customers/me").body(CustomerId.class);
        if (customer == null || customer.id() == null || customer.id() <= 0) {
            throw new IllegalStateException("Invalid customer profile");
        }
        return customer.id();
    }

    private JwtAuthenticationToken requireRole(McpTransportContext context, String... allowedRoles) {
        if (context != null && context.get(AUTHENTICATION_CONTEXT_KEY) instanceof JwtAuthenticationToken authentication
                && authentication.isAuthenticated()) {
            for (String role : allowedRoles) {
                if (authentication.getAuthorities().stream().anyMatch(authority -> role.equals(authority.getAuthority()))) {
                    return authentication;
                }
            }
        }
        throw new AccessDeniedException("Banking tool access denied");
    }

    private String get(JwtAuthenticationToken authentication, String path, Object... variables) {
        String body = request(authentication, path, variables).body(String.class);
        if (body == null || body.contains(authentication.getToken().getTokenValue()) || JWT_PATTERN.matcher(body).find()) {
            throw new IllegalStateException("Invalid banking response");
        }
        return body;
    }

    private RestClient.ResponseSpec request(JwtAuthenticationToken authentication, String path, Object... variables) {
        return restClient.get().uri(path, variables)
                .headers(headers -> headers.setBearerAuth(authentication.getToken().getTokenValue()))
                .retrieve()
                .onStatus(status -> status.value() == 401 || status.value() == 403,
                        (request, response) -> { throw new AccessDeniedException("Banking tool access denied"); })
                .onStatus(status -> !status.is2xxSuccessful(),
                        (request, response) -> { throw new IllegalStateException("Banking service unavailable"); });
    }

    private record CustomerId(Long id) {}
}
