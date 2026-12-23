package in.paise.wallet;

import java.time.Instant;
import java.util.*;
import static in.paise.wallet.Transfers.*;

public final class TransferChecks {
    private static final class MemoryStore implements Store {
        final Map<String, Long> balances = new HashMap<>(Map.of("asha", 100000L, "veer", 100000L));
        final List<Receipt> history = new ArrayList<>();

        public Map<String, Long> lockPair(String sender, String recipient) {
            var pair = new HashMap<>(balances);
            pair.keySet().retainAll(Set.of(sender, recipient));
            return pair;
        }
        public Optional<Receipt> previous(String sender, UUID key) {
            return history.stream().filter(r -> r.sender().equals(sender) && r.requestId().equals(key)).findFirst();
        }
        public void setBalance(String handle, long value) { balances.put(handle, value); }
        public Receipt recordTransfer(String from, String to, long amount, UUID key) {
            var receipt = new Receipt(history.size() + 1L, from, to, amount, key, Instant.now());
            history.add(receipt);
            return receipt;
        }
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Unexpected transfer result");
    }
    private static void fails(int status, Runnable call) {
        try { call.run(); }
        catch (Problem p) { check(p.status == status); return; }
        throw new AssertionError("Expected HTTP " + status);
    }

    public static void main(String[] args) {
        var db = new MemoryStore();
        UUID key = UUID.randomUUID();
        check(paise("13.1") == 1310 && paise("0.01") == 1 && paise("1000000.00") == 100000000);
        for (String bad : List.of("0", "1.001", "-1", "1e2", "1000000.01", "NaN", ""))
            fails(400, () -> paise(bad));
        fails(400, () -> paise(null));
        fails(400, () -> handle("!"));
        fails(400, () -> send(db, "asha", "ASHA", "10", key));
        fails(404, () -> send(db, "asha", "unknown", "10", key));
        fails(422, () -> send(db, "asha", "veer", "1000.01", key));
        var first = send(db, "asha", " Veer ", "125.50", key);
        check(!first.replayed());
        var retry = send(db, "asha", "veer", "125.5", key);
        check(retry.replayed() && retry.receipt().equals(first.receipt()));
        fails(409, () -> send(db, "asha", "veer", "1", key));
        check(db.history.size() == 1 && db.balances.get("asha") == 87450L);
        check(db.balances.get("veer") == 112550L);
        send(db, "veer", "asha", "1125.50", key);
        check(db.balances.get("veer") == 0L && db.balances.get("asha") == 200000L);

        Random random = new Random(42);
        for (int i = 0; i < 1000; i++) {
            String sender = random.nextBoolean() ? "asha" : "veer";
            String recipient = sender.equals("asha") ? "veer" : "asha";
            long value = 1 + random.nextInt(9999);
            long before = db.balances.get(sender);
            String amount = java.math.BigDecimal.valueOf(value, 2).toPlainString();
            UUID id = UUID.randomUUID();
            if (before < value) fails(422, () -> send(db, sender, recipient, amount, id));
            else {
                send(db, sender, recipient, amount, id);
                check(send(db, sender, recipient, amount, id).replayed());
                check(db.balances.get(sender) == before - value);
            }
            check(db.balances.values().stream().mapToLong(Long::longValue).sum() == 200000L);
            check(db.balances.values().stream().noneMatch(n -> n < 0));
        }
        System.out.println("Transfer rules and 1,000 randomized operations passed.");
    }
}
