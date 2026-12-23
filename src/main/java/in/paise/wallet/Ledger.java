package in.paise.wallet;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static in.paise.wallet.Transfers.*;

@Service
public class Ledger implements Transfers.Store {
    private final JdbcTemplate sql;

    public Ledger(JdbcTemplate sql) {
        this.sql = sql;
    }

    @Transactional
    public Result send(String sender, String recipient, String amount, UUID key) {
        return Transfers.send(this, sender, recipient, amount, key);
    }

    public record Summary(String handle, long balancePaise, List<Receipt> activity, boolean hasMore) {}

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Summary summary(String handle, long before) {
        long balance = sql.queryForObject("SELECT balance_paise FROM wallets WHERE handle = ?",
                Long.class, handle);
        var rows = sql.query("""
                SELECT * FROM transfers
                WHERE (sender = ? OR recipient = ?) AND id < ?
                ORDER BY id DESC LIMIT 11
                """, Ledger::receipt, handle, handle, before);
        return new Summary(handle, balance, rows.stream().limit(10).toList(), rows.size() > 10);
    }

    @Override
    public Map<String, Long> lockPair(String sender, String recipient) {
        var locked = new HashMap<String, Long>();
        // Use the same ordering for A -> B and B -> A to avoid a circular wait.
        sql.query("""
                SELECT handle, balance_paise FROM wallets
                WHERE handle IN (?, ?) ORDER BY handle FOR UPDATE
                """, rs -> { locked.put(rs.getString(1), rs.getLong(2)); }, sender, recipient);
        return locked;
    }

    @Override
    public Optional<Receipt> previous(String sender, UUID key) {
        return sql.query("SELECT * FROM transfers WHERE sender = ? AND request_id = ?",
                Ledger::receipt, sender, key).stream().findFirst();
    }

    @Override
    public void setBalance(String handle, long paise) {
        int count = sql.update("UPDATE wallets SET balance_paise = ? WHERE handle = ?", paise, handle);
        if (count != 1) throw new IllegalStateException("Wallet update failed");
    }

    @Override
    public Receipt recordTransfer(String sender, String recipient, long amount, UUID key) {
        return sql.queryForObject("""
                INSERT INTO transfers(sender, recipient, amount_paise, request_id)
                VALUES (?, ?, ?, ?) RETURNING *
                """, Ledger::receipt, sender, recipient, amount, key);
    }

    private static Receipt receipt(ResultSet rs, int row) throws SQLException {
        return new Receipt(rs.getLong("id"), rs.getString("sender"), rs.getString("recipient"),
                rs.getLong("amount_paise"), rs.getObject("request_id", UUID.class),
                rs.getTimestamp("created_at").toInstant());
    }
}
