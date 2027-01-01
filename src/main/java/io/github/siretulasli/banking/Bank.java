package io.github.siretulasli.banking;

import jakarta.persistence.*;
import org.springframework.dao.*;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Stream;

@Service
@org.springframework.context.annotation.Profile("!demo")
public class Bank implements Ledger {
    private final TransactionTemplate tx;
    private final EntityManager em;

    Bank(PlatformTransactionManager manager, EntityManager em) {
        this.em = em;
        tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.setTimeout(10);
    }

    static ResponseStatusException error(int status, String message) {
        return new ResponseStatusException(HttpStatusCode.valueOf(status),message);
    }

    public Account open() {
        return tx.execute(status -> {
            var account = new Account();
            em.persist(account);
            return account;
        });
    }

    public Account get(long id) {
        return tx.execute(status -> find(id, LockModeType.NONE));
    }

    private Account find(long id, LockModeType lock) {
        var account = em.find(Account.class,id,lock);
        if (account == null) throw error(404,"Hesap bulunamadı");
        return account;
    }

    public List<Movement> history(long id) {
        return tx.execute(status -> {
            find(id, LockModeType.NONE);
            return em.createQuery("from Movement where sourceId=:id or destinationId=:id order by id desc",Movement.class)
                    .setParameter("id",id).setMaxResults(100).getResultList();
        });
    }

    private Optional<Movement> existing(String key) {
        return em.createQuery("from Movement where requestKey=:key",Movement.class)
                .setParameter("key",key).getResultList().stream().findFirst();
    }

    public Movement apply(String key, Payment payment, Payment.Mode mode) {
        payment.validate(key);
        // Under sustained contention, stop speculating and queue for the row.
        // The final attempt still rechecks the receipt and both balances.
        for (int attempt=0; attempt<=3; attempt++) {
            var strategy = attempt == 3 ? Payment.Mode.PESSIMISTIC : mode;
            try {
                return tx.execute(status -> post(key,payment,strategy));
            } catch (DataIntegrityViolationException | jakarta.persistence.PersistenceException ex) {
                // A competing insert may have committed. Look up the receipt in a new transaction.
                var prior = tx.execute(status -> existing(key));
                if (prior.isPresent()) return prior.get().replay(payment);
                if (!(ex instanceof OptimisticLockException || ex instanceof LockTimeoutException
                        || ex instanceof PessimisticLockException)) throw ex;
            } catch (ConcurrencyFailureException conflict) {
                // Retry the entire unit of work, including the balance check.
            }
            LockSupport.parkNanos(ThreadLocalRandom.current().nextLong(500000,5000000));
        }
        throw error(503,"Hesap yoğun. Aynı anahtarla tekrar deneyin");
    }

    private Movement post(String key, Payment p, Payment.Mode mode) {
        // Serialize retries of one key, including requests touching different accounts.
        // Hash collisions only queue unrelated keys. The exact key remains unique.
        em.createNativeQuery("select 1 from pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .setParameter("key",key).getSingleResult();
        var prior = existing(key);
        if (prior.isPresent()) return prior.get().replay(p);
        var lock = mode == Payment.Mode.PESSIMISTIC ? LockModeType.PESSIMISTIC_WRITE : LockModeType.NONE;
        Map<Long,Account> accounts = new TreeMap<>();
        // Both directions of a transfer acquire rows in the same order.
        Stream.of(p.sourceId(), p.destinationId()).filter(Objects::nonNull).sorted()
                .forEach(id -> accounts.put(id,find(id,lock)));
        // Reserve the unique key before any balance check. Failure rolls back the receipt too.
        var movement = new Movement(key,p);
        em.persist(movement);
        var amount = movement.getAmount();
        if (p.sourceId()!=null) accounts.get(p.sourceId()).change(amount.negate());
        if (p.destinationId()!=null) accounts.get(p.destinationId()).change(amount);
        em.flush();
        return movement;
    }
}
