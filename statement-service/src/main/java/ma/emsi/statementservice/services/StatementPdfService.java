package ma.emsi.statementservice.services;

import ma.emsi.statementservice.dto.StatementDetails;
import ma.emsi.statementservice.dto.StatementSummary;
import ma.emsi.statementservice.dto.StatementOperationResponse;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class StatementPdfService {

    private static final Color NAVY = new Color(20, 45, 80);
    private static final Color GOLD = new Color(185, 154, 96);
    private static final Color WHITE = Color.WHITE;
    private static final Color TEXT = new Color(30, 41, 59);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color LIGHT = new Color(245, 247, 250);
    private static final Color BORDER = new Color(226, 232, 240);
    private static final Color GREEN = new Color(22, 128, 91);
    private static final Color RED = new Color(182, 69, 69);
    private static final Color LIGHT_GREEN = new Color(229, 244, 237);
    private static final Color LIGHT_RED = new Color(252, 234, 234);

    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final float MARGIN = 32;
    private static final float CONTENT_WIDTH = WIDTH - 2 * MARGIN;

    private static final int FIRST_PAGE_ROWS = 8;
    private static final int NEXT_PAGE_ROWS = 13;
    private static final float ROW_HEIGHT = 38;

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final DateTimeFormatter OP_DATE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy")
                    .withZone(ZoneOffset.UTC);

    private static final DateTimeFormatter OP_TIME =
            DateTimeFormatter.ofPattern("HH:mm")
                    .withZone(ZoneOffset.UTC);

    private static final DateTimeFormatter MONTH =
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH);

    private static final DateTimeFormatter GENERATED =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                    .withZone(ZoneOffset.UTC);

    public byte[] generate(StatementDetails details) {

        StatementSummary statement = details.statement();
        int count = details.operations().size();

        int totalPages = 1 + (int) Math.ceil(
                Math.max(0, count - FIRST_PAGE_ROWS)
                        / (double) NEXT_PAGE_ROWS
        );

        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            document.getDocumentInformation()
                    .setTitle("E-Banking - Relevé bancaire mensuel");

            document.getDocumentInformation()
                    .setAuthor("E-Banking");

            document.getDocumentInformation()
                    .setSubject("Relevé bancaire confidentiel");

            PDType1Font regular = new PDType1Font(
                    Standard14Fonts.FontName.HELVETICA);

            PDType1Font bold = new PDType1Font(
                    Standard14Fonts.FontName.HELVETICA_BOLD);

            int index = 0;

            for (int pageNumber = 1;
                 pageNumber <= totalPages;
                 pageNumber++) {

                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);

                try (PDPageContentStream stream =
                             new PDPageContentStream(document, page)) {

                    drawHeader(stream, statement, regular, bold);

                    float tableY;

                    if (pageNumber == 1) {
                        drawInformation(stream, statement, regular, bold);
                        drawSummary(stream, statement, regular, bold);
                        tableY = 448;
                    } else {
                        drawContinuation(stream, statement, regular, bold);
                        tableY = 610;
                    }

                    text(stream, bold, "Historique des opérations",
                            MARGIN, tableY + 18, 13, NAVY);

                    rightText(stream, regular,
                            count + " opération(s)",
                            WIDTH - MARGIN, tableY + 18, 9, MUTED);

                    drawTableHeader(stream, tableY, bold);

                    float y = tableY - 30;

                    int limit = pageNumber == 1
                            ? FIRST_PAGE_ROWS
                            : NEXT_PAGE_ROWS;

                    int end = Math.min(index + limit, count);

                    while (index < end) {

                        drawOperation(
                                stream,
                                details.operations().get(index),
                                y,
                                index,
                                regular,
                                bold
                        );

                        y -= ROW_HEIGHT;
                        index++;
                    }

                    if (count == 0) {
                        text(stream, regular,
                                "Aucune opération pour cette période.",
                                MARGIN + 12, y - 20, 10, MUTED);
                        y -= ROW_HEIGHT;
                    }

                    if (pageNumber == totalPages) {
                        drawTotals(stream, statement, y, bold);
                    }

                    drawFooter(
                            stream,
                            pageNumber,
                            totalPages,
                            regular,
                            bold
                    );
                }
            }

            document.save(output);
            return output.toByteArray();

        } catch (IOException e) {
            throw new IllegalStateException(
                    "Unable to generate statement PDF", e);
        }
    }

    private static void drawHeader(
            PDPageContentStream stream,
            StatementSummary statement,
            PDType1Font regular,
            PDType1Font bold) throws IOException {

        rectangle(stream, 0, HEIGHT - 116,
                WIDTH, 116, NAVY);

        rectangle(stream, 0, HEIGHT - 120,
                WIDTH, 4, GOLD);

        text(stream, bold, "E-BANKING",
                MARGIN, HEIGHT - 39, 25, WHITE);

        text(stream, regular, "D I G I T A L   B A N K I N G",
                MARGIN, HEIGHT - 58, 8, BORDER);

        text(stream, bold, "Relevé bancaire mensuel",
                MARGIN, HEIGHT - 92, 18, WHITE);

        rightText(stream, regular, "DOCUMENT CONFIDENTIEL",
                WIDTH - MARGIN, HEIGHT - 34, 8, BORDER);

        String month = MONTH.format(statement.statementMonth());
        month = month.substring(0, 1).toUpperCase(Locale.FRENCH)
                + month.substring(1);

        rightText(stream, bold, month,
                WIDTH - MARGIN, HEIGHT - 92, 12, WHITE);
    }

    private static void drawInformation(
            PDPageContentStream stream,
            StatementSummary statement,
            PDType1Font regular,
            PDType1Font bold) throws IOException {

        rectangle(stream, MARGIN, 590,
                CONTENT_WIDTH, 112, LIGHT);

        rectangle(stream, MARGIN, 590,
                3, 112, GOLD);

        text(stream, bold, "INFORMATIONS DU RELEVÉ",
                MARGIN + 14, 683, 10, NAVY);

        text(stream, regular, "Identifiant du compte",
                MARGIN + 14, 664, 9, MUTED);

        fittedText(stream, bold, statement.accountId(),
                MARGIN + 14, 649, 10, 6,
                CONTENT_WIDTH - 28, TEXT);

        text(stream, regular, "Référence du relevé",
                MARGIN + 14, 630, 9, MUTED);

        fittedText(stream, regular, statement.id().toString(),
                MARGIN + 14, 615, 9, 7, 300, TEXT);

        YearMonth month = YearMonth.from(statement.statementMonth());

        String period = DATE.format(month.atDay(1))
                + " - " + DATE.format(month.atEndOfMonth());

        rightText(stream, regular, "Période",
                WIDTH - MARGIN - 14, 664, 9, MUTED);

        // Keep period and account on separate horizontal areas.
        rightText(stream, regular, "Généré le (UTC)",
                WIDTH - MARGIN - 14, 630, 9, MUTED);

        rightText(stream, regular,
                GENERATED.format(statement.generatedAt()),
                WIDTH - MARGIN - 14, 615, 9, TEXT);

        text(stream, regular, "Période : " + period,
                MARGIN + 14, 598, 9, MUTED);
    }

    private static void drawSummary(
            PDPageContentStream stream,
            StatementSummary statement,
            PDType1Font regular,
            PDType1Font bold) throws IOException {

        text(stream, bold, "Synthèse financière",
                MARGIN, 570, 13, NAVY);

        float gap = 8;
        float cardWidth = (CONTENT_WIDTH - 3 * gap) / 4;

        drawCard(stream, MARGIN, 488, cardWidth,
                "SOLDE INITIAL", statement.openingBalance(),
                NAVY, false, regular, bold);

        drawCard(stream, MARGIN + cardWidth + gap, 488, cardWidth,
                "TOTAL CRÉDITS", statement.totalCredit(),
                GREEN, false, regular, bold);

        drawCard(stream, MARGIN + 2 * (cardWidth + gap), 488, cardWidth,
                "TOTAL DÉBITS", statement.totalDebit(),
                RED, false, regular, bold);

        drawCard(stream, MARGIN + 3 * (cardWidth + gap), 488, cardWidth,
                "SOLDE FINAL", statement.closingBalance(),
                WHITE, true, regular, bold);
    }

    private static void drawCard(
            PDPageContentStream stream,
            float x,
            float y,
            float width,
            String label,
            BigDecimal amount,
            Color amountColor,
            boolean highlighted,
            PDType1Font regular,
            PDType1Font bold) throws IOException {

        rectangle(stream, x, y, width, 68,
                highlighted ? NAVY : LIGHT);

        rectangle(stream, x, y, width, 3,
                highlighted ? GOLD : amountColor);

        text(stream, bold, label,
                x + 9, y + 49, 8,
                highlighted ? BORDER : MUTED);

        fittedText(stream, bold, money(amount),
                x + 9, y + 27, 15, 5,
                width - 18, amountColor);

        text(stream, regular, "MAD",
                x + 9, y + 12, 8,
                highlighted ? BORDER : MUTED);
    }

    private static void drawContinuation(
            PDPageContentStream stream,
            StatementSummary statement,
            PDType1Font regular,
            PDType1Font bold) throws IOException {

        rectangle(stream, MARGIN, 645,
                CONTENT_WIDTH, 57, LIGHT);

        text(stream, bold, "Suite du relevé bancaire",
                MARGIN + 12, 684, 11, NAVY);

        fittedText(stream, regular,
                "Compte : " + statement.accountId(),
                MARGIN + 12, 668, 9, 5,
                CONTENT_WIDTH - 24, TEXT);

        text(stream, regular,
                "Référence : " + statement.id(),
                MARGIN + 12, 652, 9, MUTED);
    }

    private static void drawTableHeader(
            PDPageContentStream stream,
            float y,
            PDType1Font bold) throws IOException {

        rectangle(stream, MARGIN, y - 30,
                CONTENT_WIDTH, 30, NAVY);

        text(stream, bold, "Date (UTC)",
                43, y - 19, 9, WHITE);

        text(stream, bold, "Type",
                135, y - 19, 9, WHITE);

        rightText(stream, bold, "Débit (MAD)",
                284, y - 19, 9, WHITE);

        rightText(stream, bold, "Crédit (MAD)",
                407, y - 19, 9, WHITE);

        rightText(stream, bold, "Solde (MAD)",
                WIDTH - MARGIN - 10, y - 19, 9, WHITE);
    }

    private static void drawOperation(
            PDPageContentStream stream,
            StatementOperationResponse operation,
            float y,
            int index,
            PDType1Font regular,
            PDType1Font bold) throws IOException {

        rectangle(stream, MARGIN, y - ROW_HEIGHT,
                CONTENT_WIDTH, ROW_HEIGHT,
                index % 2 == 0 ? WHITE : LIGHT);

        boolean credit = "CREDIT".equals(operation.direction());

        text(stream, regular,
                OP_DATE.format(operation.bookedAt()),
                43, y - 15, 9, TEXT);

        text(stream, regular,
                OP_TIME.format(operation.bookedAt()),
                43, y - 28, 8, MUTED);

        rectangle(stream, 130, y - 27, 55, 18,
                credit ? LIGHT_GREEN : LIGHT_RED);

        text(stream, bold,
                credit ? "CRÉDIT" : "DÉBIT",
                137, y - 21, 8,
                credit ? GREEN : RED);

        fittedRightText(stream, regular,
                credit ? "-" : money(operation.amount()),
                284, y - 21, 9, 4, 92,
                credit ? MUTED : RED);

        fittedRightText(stream, regular,
                credit ? money(operation.amount()) : "-",
                407, y - 21, 9, 4, 115,
                credit ? GREEN : MUTED);

        fittedRightText(stream, bold,
                money(operation.resultingBalance()),
                WIDTH - MARGIN - 10, y - 21,
                9, 4, 137, NAVY);

        rectangle(stream, MARGIN, y - ROW_HEIGHT,
                CONTENT_WIDTH, 0.5f, BORDER);
    }

    private static void drawTotals(
            PDPageContentStream stream,
            StatementSummary statement,
            float y,
            PDType1Font bold) throws IOException {

        rectangle(stream, MARGIN, y - 32,
                CONTENT_WIDTH, 32,
                new Color(232, 237, 243));

        text(stream, bold, "TOTAL",
                43, y - 20, 10, NAVY);

        fittedRightText(stream, bold,
                money(statement.totalDebit()),
                284, y - 20, 9, 4, 92, NAVY);

        fittedRightText(stream, bold,
                money(statement.totalCredit()),
                407, y - 20, 9, 4, 115, NAVY);

        fittedRightText(stream, bold,
                money(statement.closingBalance()),
                WIDTH - MARGIN - 10,
                y - 20, 9, 4, 137, NAVY);
    }

    private static void drawFooter(
            PDPageContentStream stream,
            int page,
            int totalPages,
            PDType1Font regular,
            PDType1Font bold) throws IOException {

        rectangle(stream, MARGIN, 51,
                CONTENT_WIDTH, 0.7f, BORDER);

        text(stream, bold,
                "E-BANKING | Service des relevés bancaires",
                MARGIN, 37, 9, NAVY);

        text(stream, regular,
                "Document personnel et confidentiel.",
                MARGIN, 24, 8, MUTED);

        text(stream, regular,
                "Opérations enregistrées à la date de génération.",
                MARGIN, 13, 7, MUTED);

        rightText(stream, regular,
                "Page " + page + " / " + totalPages,
                WIDTH - MARGIN, 37, 9, MUTED);
    }

    private static String money(BigDecimal amount) {

        DecimalFormatSymbols symbols =
                DecimalFormatSymbols.getInstance(Locale.FRANCE);

        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');

        DecimalFormat format = new DecimalFormat(
                "#,##0.00", symbols);

        format.setMinimumFractionDigits(2);

        format.setMaximumFractionDigits(
                Math.max(2, amount.stripTrailingZeros().scale()));

        return format.format(amount);
    }

    private static void rectangle(
            PDPageContentStream stream,
            float x,
            float y,
            float width,
            float height,
            Color color) throws IOException {

        stream.setNonStrokingColor(color);
        stream.addRect(x, y, width, height);
        stream.fill();
    }

    private static String safeText(
            PDType1Font font,
            String value) {

        StringBuilder result = new StringBuilder();

        for (int offset = 0; offset < value.length();) {

            int cp = value.codePointAt(offset);
            offset += Character.charCount(cp);

            String character = new String(Character.toChars(cp));

            try {
                if (Character.isISOControl(cp)) {
                    throw new IllegalArgumentException();
                }

                font.encode(character);
                result.append(character);

            } catch (IllegalArgumentException | IOException e) {
                result.append(String.format(
                        Locale.ROOT, "[U+%04X]", cp));
            }
        }

        return result.toString();
    }

    private static float textWidth(
            PDType1Font font,
            String value,
            float size) throws IOException {

        return font.getStringWidth(value) / 1000f * size;
    }

    private static void text(
            PDPageContentStream stream,
            PDType1Font font,
            String value,
            float x,
            float y,
            float size,
            Color color) throws IOException {

        stream.setNonStrokingColor(color);
        stream.beginText();
        stream.setFont(font, size);
        stream.newLineAtOffset(x, y);
        stream.showText(safeText(font, value));
        stream.endText();
    }

    private static void rightText(
            PDPageContentStream stream,
            PDType1Font font,
            String value,
            float right,
            float y,
            float size,
            Color color) throws IOException {

        String safe = safeText(font, value);

        text(stream, font, safe,
                right - textWidth(font, safe, size),
                y, size, color);
    }

    private static float fittedSize(
            PDType1Font font,
            String value,
            float size,
            float minimum,
            float maxWidth) throws IOException {

        float width = textWidth(font, value, size);

        if (width <= maxWidth) {
            return size;
        }

        // Preserve the complete value rather than truncating it.
        return Math.min(size, size * maxWidth / width);
    }

    private static void fittedText(
            PDPageContentStream stream,
            PDType1Font font,
            String value,
            float x,
            float y,
            float size,
            float minimum,
            float maxWidth,
            Color color) throws IOException {

        String safe = safeText(font, value);

        text(stream, font, safe, x, y,
                fittedSize(font, safe, size, minimum, maxWidth),
                color);
    }

    private static void fittedRightText(
            PDPageContentStream stream,
            PDType1Font font,
            String value,
            float right,
            float y,
            float size,
            float minimum,
            float maxWidth,
            Color color) throws IOException {

        String safe = safeText(font, value);

        rightText(stream, font, safe, right, y,
                fittedSize(font, safe, size, minimum, maxWidth),
                color);
    }
}