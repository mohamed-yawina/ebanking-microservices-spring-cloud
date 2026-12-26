package ma.emsi.statementservice.services;

import ma.emsi.statementservice.dto.StatementDetails;
import ma.emsi.statementservice.dto.StatementSummary;
import ma.emsi.statementservice.dto.StatementOperationResponse;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StatementPdfServiceTest {

    private final StatementPdfService service =
            new StatementPdfService();

    private static final Instant DATE =
            Instant.parse("2026-12-24T11:00:00Z");

    private StatementDetails createDetails(int count) {

        List<StatementOperationResponse> operations =
                new ArrayList<>();

        BigDecimal opening = new BigDecimal("1000.00");
        BigDecimal balance = opening;
        BigDecimal totalCredit = BigDecimal.ZERO;
        BigDecimal totalDebit = BigDecimal.ZERO;

        for (int i = 0; i < count; i++) {

            boolean credit = i % 2 == 0;

            BigDecimal amount = credit
                    ? new BigDecimal("500.00")
                    : new BigDecimal("200.00");

            BigDecimal previous = balance;

            if (credit) {
                balance = balance.add(amount);
                totalCredit = totalCredit.add(amount);
            } else {
                balance = balance.subtract(amount);
                totalDebit = totalDebit.add(amount);
            }

            operations.add(new StatementOperationResponse(
                    UUID.randomUUID(),
                    i + 1L,
                    credit ? "CREDIT" : "DEBIT",
                    amount,
                    DATE.plusSeconds(i * 60L),
                    previous,
                    balance
            ));
        }

        StatementSummary summary = new StatementSummary(
                UUID.randomUUID(),
                "49c29468-3857-4ea1-9de9-26d35989ee54",
                LocalDate.of(2026, 12, 1),
                opening,
                balance,
                totalDebit,
                totalCredit,
                count,
                DATE
        );

        return new StatementDetails(summary, operations);
    }

    @Test
    void shouldGenerateValidPdf() throws Exception {

        byte[] bytes = service.generate(createDetails(2));

        assertNotNull(bytes);
        assertTrue(bytes.length > 1000);

        try (PDDocument document = Loader.loadPDF(bytes)) {
            assertEquals(1, document.getNumberOfPages());
        }
    }

    @Test
    void shouldContainCorrectFinancialAmounts() throws Exception {

        byte[] bytes = service.generate(createDetails(2));

        try (PDDocument document = Loader.loadPDF(bytes)) {

            String text = new PDFTextStripper().getText(document);

            assertTrue(text.contains("1 000,00"));
            assertTrue(text.contains("500,00"));
            assertTrue(text.contains("200,00"));
            assertTrue(text.contains("1 300,00"));
            assertTrue(text.contains("CRÉDIT"));
            assertTrue(text.contains("DÉBIT"));
        }
    }

    @Test
    void shouldContainStatementInformation() throws Exception {

        StatementDetails details = createDetails(2);

        try (PDDocument document =
                     Loader.loadPDF(service.generate(details))) {

            String text = new PDFTextStripper().getText(document);

            assertTrue(text.contains("E-BANKING"));
            assertTrue(text.contains("Décembre 2026"));
            assertTrue(text.contains(details.statement().accountId()));
            assertTrue(text.contains(details.statement().id().toString()));
            assertTrue(text.contains("Page 1 / 1"));
            assertTrue(text.contains("confidentiel"));
        }
    }

    @Test
    void shouldGenerateMultiplePagesWithoutMissingOperations()
            throws Exception {

        StatementDetails details = createDetails(35);

        try (PDDocument document =
                     Loader.loadPDF(service.generate(details))) {

            assertEquals(4, document.getNumberOfPages());

            String text = new PDFTextStripper().getText(document);

            assertTrue(text.contains("Page 1 / 4"));
            assertTrue(text.contains("Page 4 / 4"));

            long creditCount = text.lines()
                    .flatMap(line ->
                            java.util.Arrays.stream(line.split("\\s+")))
                    .filter(word -> word.equals("CRÉDIT"))
                    .count();

            long debitCount = text.lines()
                    .flatMap(line ->
                            java.util.Arrays.stream(line.split("\\s+")))
                    .filter(word -> word.equals("DÉBIT"))
                    .count();

            assertEquals(18, creditCount);
            assertEquals(17, debitCount);
        }
    }

    @Test
    void shouldPreserveDecimalPrecision() throws Exception {

        BigDecimal amount = new BigDecimal("1234.123456789");

        StatementSummary summary = new StatementSummary(
                UUID.randomUUID(),
                "TEST-ACCOUNT",
                LocalDate.of(2026, 12, 1),
                BigDecimal.ZERO,
                amount,
                BigDecimal.ZERO,
                amount,
                1,
                DATE
        );

        StatementOperationResponse operation =
                new StatementOperationResponse(
                        UUID.randomUUID(),
                        1L,
                        "CREDIT",
                        amount,
                        DATE,
                        BigDecimal.ZERO,
                        amount
                );

        StatementDetails details =
                new StatementDetails(summary, List.of(operation));

        try (PDDocument document =
                     Loader.loadPDF(service.generate(details))) {

            String text = new PDFTextStripper().getText(document);

            assertTrue(text.contains("1 234,123456789"));
        }
    }
}