package in.paise.wallet;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import static in.paise.wallet.Transfers.*;

@RestController
@RequestMapping("/api")
public class WalletApi {
    private final JdbcTemplate sql;
    private final Ledger ledger;
    private final PasswordEncoder passwords;

    public WalletApi(JdbcTemplate sql, Ledger ledger, PasswordEncoder passwords) {
        this.sql = sql;
        this.ledger = ledger;
        this.passwords = passwords;
    }

    public record Signup(String handle, String password) {}
    public record Payment(String recipient, String amount) {}

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken(), "header", token.getHeaderName());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> register(@RequestBody Signup data) {
        String name = handle(data.handle());
        String secret = data.password();
        if (secret == null || secret.isBlank() || secret.length() < 10 ||
                secret.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new Problem(400, "Use at least 10 characters and at most 72 UTF-8 bytes.");
        }
        try {
            sql.update("INSERT INTO wallets(handle, password_hash) VALUES (?, ?)",
                    name, passwords.encode(secret));
        } catch (DuplicateKeyException ex) {
            throw new Problem(409, "Handle already taken.");
        }
        return Map.of("handle", name);
    }

    @GetMapping("/wallet")
    public Ledger.Summary wallet(Principal user, @RequestParam(name = "before", required = false) Long before) {
        return ledger.summary(user.getName(), before == null ? Long.MAX_VALUE : before);
    }

    @PostMapping("/transfers")
    public ResponseEntity<Result> send(Principal user, @RequestBody Payment data,
                                       @RequestHeader("Idempotency-Key") UUID key,
                                       @RequestHeader("X-Wallet") String expected) {
        if (!user.getName().equals(expected)) throw new Problem(409, "Account changed. Refresh the page.");
        Result result = ledger.send(user.getName(), data.recipient(), data.amount(), key);
        return ResponseEntity.status(result.replayed() ? 200 : 201).body(result);
    }

    @ExceptionHandler(Problem.class)
    public ResponseEntity<Map<String, String>> problem(Problem error) {
        return ResponseEntity.status(error.status).body(Map.of("error", error.getMessage()));
    }
}
