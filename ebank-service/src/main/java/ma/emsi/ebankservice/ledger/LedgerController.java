package ma.emsi.ebankservice.ledger;

import lombok.RequiredArgsConstructor;
import ma.emsi.ebankservice.services.BankAccountService;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/accounts/{id}/operations")
@RequiredArgsConstructor
public class LedgerController {

    private final Ledger ledger;
    private final BankAccountService bankAccountService;

    @PostMapping
    public Ledger.Entry post(
            @PathVariable String id,
            @RequestBody Ledger.Request request,
            JwtAuthenticationToken authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(UNAUTHORIZED);
        }

        boolean advisor = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADVISOR".equals(a.getAuthority()));

        boolean client = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CLIENT".equals(a.getAuthority()));

        if (!advisor) {
            if (!client || request.direction() != Ledger.Direction.CREDIT) {
                throw new ResponseStatusException(FORBIDDEN);
            }

            bankAccountService.getAccountById(id, authentication);
        }

        return ledger.post(id, request);
    }

    @GetMapping
    public List<Ledger.Entry> history(
            @PathVariable String id,
            @RequestParam(defaultValue = "0") long after) {

        return ledger.history(id, after);
    }
}