package ma.emsi.statementservice.clients;

import ma.emsi.statementservice.dto.StatementOperation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.HttpClientErrorException;

import java.time.YearMonth;
import java.util.List;

@Component
public class EbankStatementClient {

    private static final int PAGE_SIZE = 500;

    private final RestClient client;
    private final StatementTokenProvider tokenProvider;

    public EbankStatementClient(
            StatementTokenProvider tokenProvider,
            @Value("${STATEMENT_EBANK_URL:http://localhost:8082}")
            String ebankUrl) {

        this.tokenProvider = tokenProvider;

        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(15000);

        this.client = RestClient.builder()
                .baseUrl(ebankUrl)
                .requestFactory(factory)
                .build();
    }

    public List<StatementOperation> readPage(
            YearMonth month, long after) {

        if (month == null || after < 0) {
            throw new IllegalArgumentException(
                    "Invalid statement page parameters");
        }

        String token = tokenProvider.getToken();
        List<StatementOperation> operations;

        try {
            operations = requestPage(month, after, token);
        } catch (HttpClientErrorException.Unauthorized ex) {
            tokenProvider.invalidate(token);

            operations = requestPage(
                    month, after, tokenProvider.getToken());
        }

        if (operations == null || operations.size() > PAGE_SIZE) {
            throw new IllegalStateException(
                    "Invalid Ebank response");
        }

        long previousSequence = after;

        for (StatementOperation operation : operations) {
            if (operation == null ||
                    operation.ledgerSequence() <= previousSequence) {
                throw new IllegalStateException(
                        "Invalid ledger sequence");
            }

            previousSequence = operation.ledgerSequence();
        }

        return List.copyOf(operations);
    }

    private List<StatementOperation> requestPage(
            YearMonth month, long after, String token) {

        return client.get()
                .uri(builder -> builder
                        .path("/internal/statements/operations")
                        .queryParam("month", month.toString())
                        .queryParam("after", after)
                        .queryParam("limit", PAGE_SIZE)
                        .build())
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(new ParameterizedTypeReference<
                        List<StatementOperation>>() {});
    }
}