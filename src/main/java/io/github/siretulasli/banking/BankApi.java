package io.github.siretulasli.banking;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class BankApi {
    private final Ledger bank;
    BankApi(Ledger bank) { this.bank=bank; }

    @GetMapping("/mode")
    java.util.Map<String,String> mode() {
        return java.util.Map.of("storage",bank instanceof DemoLedger ? "demo" : "postgresql");
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    Account open() { return bank.open(); }

    @GetMapping("/accounts/{id}")
    Account get(@PathVariable long id) { return bank.get(id); }

    @GetMapping("/accounts/{id}/transactions")
    List<Movement> history(@PathVariable long id) { return bank.history(id); }

    @PostMapping("/transactions")
    Movement post(@RequestHeader("Idempotency-Key") String key,
                  @RequestParam(defaultValue="PESSIMISTIC") Payment.Mode mode,
                  @Valid @RequestBody Payment payment) {
        return bank.apply(key,payment,mode);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail problem(ResponseStatusException e) {
        return ProblemDetail.forStatusAndDetail(e.getStatusCode(),e.getReason());
    }
}
