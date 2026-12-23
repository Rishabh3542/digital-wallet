# REST API

The local base URL is `http://127.0.0.1:8080/api`. Keep cookies from each response, including the first CSRF request. Use a separate cookie jar for each signed-in account.

| Method | Path | Input | Success |
| --- | --- | --- | --- |
| GET | /csrf | No sign-in required | 200 with token and header name |
| POST | /register | JSON handle and password | 201 with normalized handle |
| POST | /login | Form fields username and password | 204 and session cookie |
| GET | /wallet | Optional before parameter containing the last receipt ID on the previous page | 200 with balancePaise, handle, activity and hasMore |
| POST | /transfers | JSON recipient and amount plus two request headers | 201 for a new transfer or 200 for a replay |
| POST | /logout | Empty body | 204 and session invalidation |

For each POST, first GET /csrf with the same cookies. Put the returned token into the header whose name is in the response. Fetch a fresh token after logging in or out. The working [Python client](../scripts/smoke.py) shows this process.

## Transfer example

With an authenticated session for asha_demo, use these request headers. Generate a different UUID for each new payment. Keep the original ID when retrying the same payment.

```http
POST /api/transfers HTTP/1.1
Content-Type: application/json
X-CSRF-TOKEN: <current token>
Cookie: JSESSIONID=<current session>
X-Wallet: asha_demo
Idempotency-Key: a397080f-8ee3-4015-9e35-cdac5fada419

{"recipient":"veer_demo","amount":"125.50"}
```

Example response, with an illustrative receipt ID and timestamp

```json
{
  "receipt": {
    "id": 7,
    "sender": "asha_demo",
    "recipient": "veer_demo",
    "amountPaise": 12550,
    "requestId": "a397080f-8ee3-4015-9e35-cdac5fada419",
    "createdAt": "2026-12-23T09:30:00Z"
  },
  "replayed": false
}
```

The sender is the authenticated principal. X-Wallet is a cross-check against a stale browser tab. It cannot authorize a different account. Handle matching trims surrounding spaces and normalizes to lowercase. Handles use 3–24 ASCII letters, digits or underscores and start with a letter. Passwords require at least 10 characters and at most 72 UTF-8 bytes.

Use a decimal string in rupees from 0.01 through 1000000.00, without commas. Balances and receipts use integer paise. The opening balance is 100000 paise. IDs in examples are fictional.

| Status | Meaning |
| --- | --- |
| 400 | Invalid input, missing headers, malformed UUID or self-transfer |
| 401 | Session missing or invalid login |
| 403 | Missing or stale CSRF token |
| 404 | Recipient missing |
| 409 | Duplicate handle, changed account or reuse of a successful key with different payment details |
| 422 | Insufficient balance |
| 5xx or network interruption | Check history. If the result is uncertain, retry the original request with its original key. |

Failed payments have no receipt. A new attempt after a validation failure can be evaluated again. A committed payment keeps its ID for the lifetime of its transfer row. The browser caches a pending ID in session storage for the current tab. Closing the tab can lose this ID.
