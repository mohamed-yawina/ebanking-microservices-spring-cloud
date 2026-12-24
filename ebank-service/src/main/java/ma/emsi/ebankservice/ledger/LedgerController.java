package ma.emsi.ebankservice.ledger;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/accounts/{id}/operations")
@RequiredArgsConstructor
public class LedgerController {
    private final Ledger ledger;

    @PostMapping
    public Ledger.Entry post(@PathVariable String id, @RequestBody Ledger.Request request) {
        return ledger.post(id, request);
    }

    @GetMapping
    public List<Ledger.Entry> history(@PathVariable String id, @RequestParam(defaultValue = "0") long after) {
        return ledger.history(id, after);
    }
}
