package io.github.siretulasli.banking;

import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** A serialized, volatile demo. Lock strategy experiments require PostgreSQL. */
@Service
@Profile("demo")
class DemoLedger implements Ledger {
    private final Map<Long,Account> accounts = new HashMap<>();
    private final LinkedHashMap<String,Movement> receipts = new LinkedHashMap<>();

    public synchronized Account open() {
        var a = new Account(accounts.size()+1L);
        accounts.put(a.getId(),a);
        return a.snapshot();
    }

    public synchronized Account get(long id) {
        var a=accounts.get(id);
        if (a==null) throw Bank.error(404,"Hesap bulunamadı");
        return a.snapshot();
    }

    public synchronized List<Movement> history(long id) {
        get(id);
        return receipts.reversed().values().stream()
                .filter(m -> Objects.equals(id,m.getSourceId()) || Objects.equals(id,m.getDestinationId()))
                .limit(100).toList();
    }

    public synchronized Movement apply(String key, Payment p, Payment.Mode mode) {
        p.validate(key);
        if (mode==Payment.Mode.OPTIMISTIC) throw Bank.error(400,"Kilit karşılaştırması PostgreSQL gerektirir");
        if (receipts.containsKey(key)) return receipts.get(key).replay(p);
        var receipt = new Movement(receipts.size()+1L,key,p);
        // Publish only after both private copies have passed the balance checks.
        var changes = new ArrayList<Account>();
        if (p.sourceId()!=null) {
            var from=get(p.sourceId());
            from.change(receipt.getAmount().negate());
            changes.add(from);
        }
        if (p.destinationId()!=null) {
            var to=get(p.destinationId());
            to.change(receipt.getAmount());
            changes.add(to);
        }
        for (var a:changes) {
            a.advanceVersion();
            accounts.put(a.getId(),a);
        }
        receipts.put(key,receipt);
        return receipt;
    }
}
