package io.github.siretulasli.banking;

import java.util.List;

interface Ledger {
    Account open();
    Account get(long id);
    List<Movement> history(long id);
    Movement apply(String key, Payment payment, Payment.Mode mode);
}
