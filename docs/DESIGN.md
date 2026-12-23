# Design walkthrough

## Why store paise?

₹125.50 becomes 12,550 paise. The server validates decimal precision, uses BigDecimal for conversion, then uses long arithmetic. The UI formats values for display. A value with three decimal places is rejected rather than silently rounded.

## What if two payments arrive together?

Start with ₹1,000. Two different requests each try to send ₹700. PostgreSQL locks both accounts in a consistent order. The first transaction to acquire the locks can commit, leaving ₹300. The other sees the new balance and fails with HTTP 422. Reversing the payment direction still acquires the same pair of rows in the same order. This reduces deadlock risk.

A duplicate request is different. When both requests share the sender, key, recipient and amount, the second returns the first receipt. The replay check runs before the balance check so an exhausted sender can still retrieve the original success.

## What if the application stops midway?

Ledger.send is the Spring transaction boundary. PostgreSQL commits the debit, credit and transfer record together. If inserting the receipt raises a runtime database error, Spring rolls back the earlier updates. A lost HTTP response after the commit is handled by the idempotency key.

## How to verify balances independently

The following read-only query compares the stored balance to the opening grant plus incoming transfers minus outgoing transfers. A consistent database returns zero rows. Run it in a PostgreSQL client connected to the demo database. With Compose, open the client with `docker compose exec db psql -U paise -d paise`.

```sql
WITH changes AS (
    SELECT recipient AS handle, amount_paise AS delta FROM transfers
    UNION ALL
    SELECT sender AS handle, -amount_paise AS delta FROM transfers
)
SELECT w.handle, w.balance_paise,
       100000 + COALESCE(SUM(c.delta), 0) AS expected_paise
FROM wallets w
LEFT JOIN changes c ON c.handle = w.handle
GROUP BY w.handle, w.balance_paise
HAVING w.balance_paise <> 100000 + COALESCE(SUM(c.delta), 0);
```

## Interview demonstration

1. Run the two-account example in the README. Show that both users see the same receipt ID.
2. Explain how the server identifies the current account and why CSRF protection matters for cookies.
3. Open the concurrent tests in scripts/smoke.py. Compare duplicate retries with competing independent payments.
4. Discuss the limits of one app process. Sessions live in memory, a busy wallet serializes transfers, and a local database volume is a single point of failure.

## Extensions to implement yourself

- Add a date filter and CSV export restricted to the signed-in user's history.
- Introduce versioned migrations and separate database privileges for migrations and runtime queries.
- Add a reversal as a new, linked compensating transfer. Test two simultaneous reversal requests.
- Add a transactional outbox for notifications before considering an event broker. Decide how consumers will deduplicate events.
