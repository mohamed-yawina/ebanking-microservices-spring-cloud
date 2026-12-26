package ma.emsi.creditservice.telegram;

import ma.emsi.creditservice.security.CreditContextResolver;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import static java.nio.charset.StandardCharsets.UTF_8;

@RestController
@RequestMapping("/credits/me/telegram")
public class TelegramLinks {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate db;
    private final CreditContextResolver contexts;

    public TelegramLinks(JdbcTemplate db, CreditContextResolver contexts) {
        this.db = db;
        this.contexts = contexts;
    }

    static String nonce() {
        byte[] value = new byte[18];
        RANDOM.nextBytes(value);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(UTF_8));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> issue(@AuthenticationPrincipal Jwt jwt) {
        long customer = contexts.requireCustomer().customerId();
        String code = nonce();
        int issued = db.update("""
                INSERT INTO telegram_links(subject, customer_id, code_hash, expires_at)
                VALUES (?, ?, ?, now() + interval '5 minutes')
                ON CONFLICT (subject) DO UPDATE SET code_hash = excluded.code_hash, expires_at = excluded.expires_at
                WHERE telegram_links.telegram_id IS NULL AND telegram_links.customer_id = excluded.customer_id
                """, jwt.getSubject(), customer, digest(code));
        if (issued == 0) return ResponseEntity.status(409).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("code", code));
    }

    @DeleteMapping
    public ResponseEntity<Void> revoke(@AuthenticationPrincipal Jwt jwt) {
        db.update("DELETE FROM telegram_links WHERE subject = ?", jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}
