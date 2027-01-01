package io.github.siretulasli.banking;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.web.server.ResponseStatusException;

class AccountTest {
    @Test void overdraftLeavesExactBalance() {
        Account account = new Account();
        account.change(new BigDecimal("0.10"));
        account.change(new BigDecimal("0.20"));
        assertThrows(ResponseStatusException.class, () -> account.change(new BigDecimal("-0.31")));
        assertEquals(new BigDecimal("0.30"),account.getBalance());
    }

    @Test void sameAccountTransferIsInvalid() {
        Payment self = new Payment(Payment.Kind.TRANSFER,1L,1L,BigDecimal.ONE);
        assertThrows(ResponseStatusException.class, () -> self.validate("same"));
    }
}
