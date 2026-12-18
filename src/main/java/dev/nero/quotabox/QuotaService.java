package dev.nero.quotabox;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class QuotaService {
    private final JdbcTemplate db;

    public QuotaService(JdbcTemplate db) {
        this.db = db;
    }

    public record Account(UUID id, String name, int balance) {}
    public record Receipt(UUID requestId, int units, int balanceAfter) {}

    public Account create(QuotaController.Create request) {
        if (request.name() == null || request.name().isBlank() || request.name().strip().length() > 80 ||
                request.credits() == null || request.credits() < 0 || request.credits() > 1000000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name and 0–1000000 integer credits required");
        }
        UUID id = UUID.randomUUID();
        String name = request.name().strip();
        db.update("INSERT INTO quota_account(id,name,balance) VALUES (?,?,?)", id, name, request.credits());
        return new Account(id, name, request.credits());
    }

    public Account account(UUID id) {
        return findAccount(id, false);
    }

    private Account findAccount(UUID id, boolean lock) {
        String sql = "SELECT id,name,balance FROM quota_account WHERE id=?" + (lock ? " FOR UPDATE" : "");
        return db.query(sql, (row, number) -> new Account(row.getObject("id", UUID.class),
                row.getString("name"), row.getInt("balance")), id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
    }

    @Transactional
    public Receipt consume(UUID id, QuotaController.Consume request) {
        if (request.requestId() == null || request.units() == null || request.units() <= 0 ||
                request.units() > 1000000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UUID requestId and 1–1000000 integer units required");
        }
        Account account = findAccount(id, true);
        List<Receipt> previous = db.query(
                "SELECT request_id,units,balance_after FROM quota_use WHERE account_id=? AND request_id=?",
                (row, number) -> new Receipt(row.getObject("request_id", UUID.class),
                        row.getInt("units"), row.getInt("balance_after")), id, request.requestId());
        if (!previous.isEmpty()) {
            Receipt receipt = previous.getFirst();
            if (receipt.units() != request.units()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Request ID already used with different units");
            }
            return receipt;
        }
        if (account.balance() < request.units()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient credits");
        }
        int balanceAfter = account.balance() - request.units();
        db.update("UPDATE quota_account SET balance=? WHERE id=?", balanceAfter, id);
        db.update("INSERT INTO quota_use(account_id,request_id,units,balance_after) VALUES (?,?,?,?)",
                id, request.requestId(), request.units(), balanceAfter);
        return new Receipt(request.requestId(), request.units(), balanceAfter);
    }

    public List<Receipt> history(UUID id) {
        account(id);
        return db.query("SELECT request_id,units,balance_after FROM quota_use WHERE account_id=? ORDER BY sequence",
                (row, number) -> new Receipt(row.getObject("request_id", UUID.class),
                        row.getInt("units"), row.getInt("balance_after")), id);
    }
}
