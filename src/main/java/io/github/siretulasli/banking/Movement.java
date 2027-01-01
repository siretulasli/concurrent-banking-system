package io.github.siretulasli.banking;

import jakarta.persistence.*;
import java.time.Instant;
import java.math.BigDecimal;

@Entity
@Table(name="financial_transactions")
public class Movement {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(unique=true, nullable=false, length=100)
    private String requestKey;
    @Enumerated(EnumType.STRING) private Payment.Kind type;
    private Long sourceId;
    private Long destinationId;
    @Column(precision=19, scale=2) private BigDecimal amount;
    private Instant createdAt;

    protected Movement() {}
    Movement(long id, String key, Payment p) {
        this(key,p);
        this.id = id;
    }
    Movement(String key, Payment p) {
        requestKey = key;
        type = p.type();
        sourceId = p.sourceId();
        destinationId = p.destinationId();
        amount = p.amount().setScale(2);
        createdAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }
    public Long getId() { return id; }
    public Payment.Kind getType() { return type; }
    public Long getSourceId() { return sourceId; }
    public Long getDestinationId() { return destinationId; }
    public BigDecimal getAmount() { return amount; }
    public Instant getCreatedAt() { return createdAt; }

    Movement replay(Payment p) {
        if (type != p.type() || !java.util.Objects.equals(sourceId,p.sourceId())
                || !java.util.Objects.equals(destinationId,p.destinationId()) || amount.compareTo(p.amount()) != 0)
            throw Bank.error(409,"Bu anahtar başka bir işlem için kullanılmış");
        return this;
    }
}
