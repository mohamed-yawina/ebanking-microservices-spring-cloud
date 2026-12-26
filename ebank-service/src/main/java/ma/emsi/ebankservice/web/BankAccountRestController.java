
package ma.emsi.ebankservice.web;

import lombok.RequiredArgsConstructor;
import ma.emsi.ebankservice.entities.BankAccount;
import ma.emsi.ebankservice.ledger.Ledger;
import ma.emsi.ebankservice.models.BankAccountResponse;

import ma.emsi.ebankservice.services.BankAccountService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/accounts")
@RequiredArgsConstructor
public class BankAccountRestController {


    private final BankAccountService bankAccountService;
    private final Ledger ledger;
    // 1. Récupérer tous les comptes
    @GetMapping
    public List<BankAccount> getAllAccounts() {
        return ledger.accounts();
    }

    // 2. Récupérer un compte par son ID
    @GetMapping("/{id}")
    public BankAccount getAccountById(@PathVariable String id, JwtAuthenticationToken authentication) {
        return bankAccountService.getAccountById(id, authentication);
    }

    // 3. Récupérer les comptes d'un client
    @GetMapping("/customer/{customerId}")
    public List<BankAccount> getAccountsByCustomer(
            @PathVariable Long customerId, JwtAuthenticationToken authentication) {
        return bankAccountService.getAccountsByCustomer(customerId, authentication);
    }

    // 4. Créer un compte bancaire
    @PostMapping
    public ResponseEntity<BankAccount> createAccount(
            @RequestBody BankAccount account) {

        account.setId(UUID.randomUUID().toString());
        account.setCreatedAt(LocalDate.now());

        BankAccount savedAccount = ledger.open(account);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(savedAccount);
    }

    // 5. Modifier un compte bancaire
    @PutMapping("/{id}")
    public BankAccount updateAccount(
            @PathVariable String id,
            @RequestBody BankAccount account, JwtAuthenticationToken authentication) {

        return ledger.update(id, account);
    }

    // 6. Supprimer un compte bancaire
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAccount(
            @PathVariable String id) {

        ledger.close(id);

        return ResponseEntity.noContent().build();
    }

    // 7. Récupérer un compte avec les informations du client
    // Communication entre EBank Service et Customer Service via OpenFeign

    @GetMapping("/{id}/details")
    public BankAccountResponse getAccountDetails(
            @PathVariable String id, JwtAuthenticationToken authentication) {
        return bankAccountService.getAccountDetails(id, authentication);
    }

}
