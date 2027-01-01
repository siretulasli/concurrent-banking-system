package io.github.siretulasli.banking;

import java.math.BigDecimal;
import jakarta.validation.constraints.*;

public record Payment(
        @NotNull Kind type, @Positive Long sourceId, @Positive Long destinationId,
        @NotNull @Positive @Digits(integer=17, fraction=2) BigDecimal amount) {
    public enum Kind { DEPOSIT, WITHDRAWAL, TRANSFER }
    public enum Mode { OPTIMISTIC, PESSIMISTIC }

    void validate(String key) {
        if (!key.matches("[a-zA-Z0-9._:-]{1,100}")) throw Bank.error(400,"Geçersiz Idempotency-Key");
        boolean from = sourceId != null;
        boolean to = destinationId != null;
        boolean valid = switch(type) {
            case DEPOSIT -> !from && to;
            case WITHDRAWAL -> from && !to;
            case TRANSFER -> from && to && !sourceId.equals(destinationId);
        };
        if (!valid) throw Bank.error(400, "İşlem türü ile hesaplar uyuşmuyor");
    }
}
