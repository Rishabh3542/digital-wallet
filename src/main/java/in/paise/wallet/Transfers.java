package in.paise.wallet;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** All monetary calculations use integer paise. A caller owns the database transaction. */
public final class Transfers {
    private Transfers() {}

    public record Receipt(long id, String sender, String recipient, long amountPaise,
                          UUID requestId, Instant createdAt) {}
    public record Result(Receipt receipt, boolean replayed) {}

    public interface Store {
        Map<String, Long> lockPair(String sender, String recipient);
        Optional<Receipt> previous(String sender, UUID key);
        void setBalance(String handle, long paise);
        Receipt recordTransfer(String sender, String recipient, long amount, UUID key);
    }

    public static final class Problem extends RuntimeException {
        public final int status;
        public Problem(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    public static String handle(String raw) {
        String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (!value.matches("[a-z][a-z0-9_]{2,23}")) {
            throw new Problem(400, "Use 3–24 letters, digits or underscores, starting with a letter.");
        }
        return value;
    }

    public static long paise(String amount) {
        if (amount == null || !amount.matches("[0-9]{1,7}([.][0-9]{1,2})?")) {
            throw new Problem(400, "Enter a rupee amount with at most two decimal places.");
        }
        long value = new BigDecimal(amount).movePointRight(2).longValueExact();
        if (value < 1 || value > 100_000_000L) {
            throw new Problem(400, "Send between ₹0.01 and ₹10,00,000.");
        }
        return value;
    }

    public static Result send(Store db, String from, String to, String amount, UUID key) {
        String sender = handle(from);
        String recipient = handle(to);
        long value = paise(amount);
        if (key == null) throw new Problem(400, "A request ID is required.");
        if (sender.equals(recipient)) throw new Problem(400, "Choose another wallet.");

        // A sender lock serializes retries, including two requests arriving simultaneously.
        Map<String, Long> balances = db.lockPair(sender, recipient);
        Optional<Receipt> prior = db.previous(sender, key);
        if (prior.isPresent()) {
            Receipt receipt = prior.get();
            if (!receipt.recipient().equals(recipient) || receipt.amountPaise() != value) {
                throw new Problem(409, "Request ID already used for a different transfer.");
            }
            return new Result(receipt, true);
        }
        if (balances.size() != 2) throw new Problem(404, "Wallet not found.");
        long available = balances.get(sender);
        if (available < value) throw new Problem(422, "Insufficient demo balance.");
        long credited = Math.addExact(balances.get(recipient), value);
        db.setBalance(sender, available - value);
        db.setBalance(recipient, credited);
        return new Result(db.recordTransfer(sender, recipient, value, key), false);
    }
}
