package ma.emsi.creditservice.telegram;

import ma.emsi.creditservice.dto.CreditRequestCreateDTO;
import ma.emsi.creditservice.enums.SubmissionChannel;
import ma.emsi.creditservice.services.CreditCustomerContext;
import ma.emsi.creditservice.services.CreditRequestService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import static java.nio.charset.StandardCharsets.UTF_8;
import static ma.emsi.creditservice.telegram.TelegramLinks.*;

@RestController
public class TelegramCredit {
    private final JdbcTemplate db;
    private final CreditRequestService credits;
    private final String proofKey;

    public TelegramCredit(JdbcTemplate db, CreditRequestService credits, @Value("${TELEGRAM_PROOF_KEY:}") String key) {
        this.db = db;
        this.credits = credits;
        this.proofKey = key;
    }

    // The signed event binds a private Telegram message to this exact delegated token.
    record Event(long sender, long message, String text) {}

    private Event verify(Jwt jwt, String envelope) {
        try {
            if (envelope.length() > 650 || !proofKey.matches("[a-f0-9]{64}")) throw denied();
            String[] parts = envelope.split("\\.", -1);
            if (parts.length != 2) throw denied();
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(HexFormat.of().parseHex(proofKey), "HmacSHA256"));
            byte[] expected = mac.doFinal((jwt.getId() + "." + parts[0]).getBytes(UTF_8));
            if (!MessageDigest.isEqual(expected, HexFormat.of().parseHex(parts[1]))) throw denied();
            String[] fields = new String(Base64.getUrlDecoder().decode(parts[0]), UTF_8).split(":", 4);
            if (fields.length != 4) throw denied();
            long time = Long.parseLong(fields[0]);
            long now = Instant.now().getEpochSecond();
            var event = new Event(Long.parseLong(fields[1]), Long.parseLong(fields[2]), fields[3]);
            if (time < now - 60 || time > now + 5 || event.sender <= 0 || event.message <= 0) throw denied();
            return event;
        } catch (IllegalArgumentException | java.security.GeneralSecurityException error) {
            throw denied();
        }
    }

    private static ResponseStatusException denied() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private record Link(long customer, String stage, boolean valid, BigDecimal amount, Integer months, byte[] proof) {}

    @PostMapping(value = "/internal/telegram/credit", produces = "text/plain;charset=UTF-8")
    @Transactional
    public String handle(@AuthenticationPrincipal Jwt jwt, @RequestHeader("X-Telegram-Proof") String proof) {
        Event event = verify(jwt, proof);
        String text = event.text;
        long sender = event.sender;
        if (text.matches("/lier [A-Za-z0-9_-]{24}")) {
            int linked = db.update("""
                    UPDATE telegram_links SET telegram_id = ?, last_message = ?, code_hash = NULL, expires_at = NULL
                    WHERE code_hash = ? AND expires_at > clock_timestamp() AND telegram_id IS NULL
                    AND NOT EXISTS (SELECT 1 FROM telegram_links WHERE telegram_id = ?)
                    """, sender, event.message, digest(text.substring(6)), sender);
            if (linked != 1) throw denied();
            return "Association réussie. Tapez /credit pour commencer.";
        }

        // The update locks the link through creation and rejects duplicates and reordered messages.
        var rows = db.query("""
                UPDATE telegram_links SET last_message = ? WHERE telegram_id = ? AND last_message < ?
                RETURNING customer_id, stage, expires_at > clock_timestamp(), amount, months, confirmation_hash
                """, (rs, i) -> new Link(rs.getLong(1), rs.getString(2), rs.getBoolean(3),
                rs.getBigDecimal(4), rs.getObject(5, Integer.class), rs.getBytes(6)), event.message, sender, event.message);
        if (rows.isEmpty()) throw denied();
        var link = rows.get(0);
        // Read-only credit status for the verified Telegram customer.
        if ("/statut".equals(text) || text.startsWith("/statut ")) {
            var customer = new CreditCustomerContext(
                    link.customer, SubmissionChannel.TELEGRAM);

            if ("/statut".equals(text)) {
                var page = credits.listOwn(customer,
                        org.springframework.data.domain.PageRequest.of(0, 10));

                if (page.isEmpty()) {
                    return "Vous n'avez aucune demande de crédit.";
                }

                var response = new StringBuilder("Vos demandes de crédit\n\n");

                for (var request : page.getContent()) {
                    response.append(formatStatus(request)).append("\n\n");
                }

                response.append("Total : ").append(page.getTotalElements());

                if (page.hasNext()) {
                    response.append("\nSeules les 10 demandes les plus récentes sont affichées.");
                }

                response.append("\n/statut REFERENCE pour consulter une demande précise.");

                return response.toString();
            }

            String reference = text.substring(8).trim();

            if (!reference.matches("CR-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                return "Format attendu : /statut CR-...";
            }

            try {
                return formatStatus(
                        credits.getOwnByReference(customer, reference));
            } catch (ma.emsi.creditservice.exceptions.CreditNotFoundException error) {
                return "Demande introuvable ou non accessible.";
            }
        }

        if ("/annuler".equals(text)) {
            clear(sender);
            return "Demande annulée.";
        }
        if ("/credit".equals(text)) {
            db.update("""
                    UPDATE telegram_links SET stage='AMOUNT', expires_at=clock_timestamp()+interval '5 minutes',
                    amount=NULL, months=NULL, confirmation_hash=NULL WHERE telegram_id=?
                    """, sender);
            return "Montant en MAD ? Vous avez 5 minutes. /annuler pour quitter.";
        }
        if (link.stage == null || !link.valid) {
            clear(sender);
            return "Aucune demande en cours ou délai expiré. Tapez /credit.";
        }
        return switch (link.stage) {
            case "AMOUNT" -> {
                if (!text.matches("[0-9]{1,16}([.,][0-9]{1,2})?")) yield "Montant positif attendu en MAD.";
                var amount = new BigDecimal(text.replace(',', '.'));
                if (amount.signum() <= 0) yield "Montant positif attendu en MAD.";
                db.update("UPDATE telegram_links SET amount=?, stage='MONTHS' WHERE telegram_id=?", amount, sender);
                yield "Durée en mois ?";
            }
            case "MONTHS" -> {
                if (!text.matches("[1-9][0-9]{0,9}") || Long.parseLong(text) > Integer.MAX_VALUE)
                    yield "Nombre entier positif de mois attendu.";
                String nonce = nonce();
                db.update("UPDATE telegram_links SET months=?, confirmation_hash=?, stage='CONFIRM' WHERE telegram_id=?",
                        Integer.parseInt(text), digest(nonce), sender);
                yield link.amount.toPlainString() + " MAD sur " + text + " mois. /annuler ou /confirmer " + nonce;
            }
            case "CONFIRM" -> {
                if (!text.matches("/confirmer [A-Za-z0-9_-]{24}")
                        || !MessageDigest.isEqual(link.proof, digest(text.substring(11)))) {
                    yield "Utilisez la commande exacte du récapitulatif ou /annuler.";
                }
                clear(sender);
                var created = credits.create(new CreditCustomerContext(link.customer, SubmissionChannel.TELEGRAM),
                        new CreditRequestCreateDTO(link.amount, link.months));
                yield "Demande enregistrée sous la référence " + created.reference();
            }
            default -> throw denied();
        };
    }

    private static String formatStatus(
            ma.emsi.creditservice.dto.CreditRequestResponseDTO request) {

        String status = switch (request.status()) {
            case PENDING -> "EN ATTENTE";
            case ACCEPTED -> "ACCEPTÉE";
            case REFUSED -> "REFUSÉE";
        };

        String channel = switch (request.channel()) {
            case ANGULAR -> "Angular";
            case TELEGRAM -> "Telegram";
        };

        return "Référence : " + request.reference()
                + "\nMontant : " + request.amount().toPlainString() + " MAD"
                + "\nDurée : " + request.durationMonths() + " mois"
                + "\nStatut : " + status
                + "\nCanal : " + channel;
    }

    private void clear(long sender) {
        db.update("""
                UPDATE telegram_links SET stage=NULL, amount=NULL, months=NULL, confirmation_hash=NULL,
                expires_at=NULL WHERE telegram_id=?
                """, sender);
    }
}
