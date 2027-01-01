package io.github.siretulasli.banking;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="accounts")
public class Account {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(nullable=false, unique=true)
    private String accountNumber = UUID.randomUUID().toString();
    @Column(nullable=false, precision=19, scale=2)
    private BigDecimal balance = new BigDecimal("0.00");
    @Version private long version;
    private Instant createdAt = Instant.now();

    protected Account() {}
    Account(long id) { this.id=id; }
    Account snapshot() {
        var copy = new Account(id);
        copy.accountNumber = accountNumber;
        copy.balance = balance;
        copy.version = version;
        copy.createdAt = createdAt;
        return copy;
    }
    void advanceVersion() { version++; }
    public Long getId() { return id; }
    public String getAccountNumber() { return accountNumber; }
    public BigDecimal getBalance() { return balance; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }

    void change(BigDecimal delta) {
        var next = balance.add(delta);
        if (next.signum() < 0) throw Bank.error(409, "Yetersiz bakiye");
        if (next.precision() > 19) throw Bank.error(409, "Bakiye limiti aşıldı");
        balance = next;
    }
}
