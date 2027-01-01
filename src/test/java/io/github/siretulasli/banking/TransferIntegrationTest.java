package io.github.siretulasli.banking;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class TransferIntegrationTest {
    @Autowired Ledger ledger;

    @ParameterizedTest
    @EnumSource(Payment.Mode.class)
    void destinationOverflowRollsBackDebitAndReceipt(Payment.Mode mode) {
        long a = ledger.open().getId();
        long b = ledger.open().getId();
        String key = UUID.randomUUID().toString();
        ledger.apply(key+"-a", new Payment(Payment.Kind.DEPOSIT,null,a,BigDecimal.TEN),mode);
        ledger.apply(key+"-b", new Payment(Payment.Kind.DEPOSIT,null,b,new BigDecimal("99999999999999999.99")),mode);
        var transfer = new Payment(Payment.Kind.TRANSFER,a,b,BigDecimal.ONE);
        var error = assertThrows(ResponseStatusException.class, () -> ledger.apply(key,transfer,mode));
        assertEquals(409,error.getStatusCode().value());
        assertEquals(new BigDecimal("10.00"),ledger.get(a).getBalance());
        assertEquals(new BigDecimal("99999999999999999.99"),ledger.get(b).getBalance());
        assertEquals(1,ledger.history(a).size());
        assertEquals(1,ledger.history(b).size());
    }
}
