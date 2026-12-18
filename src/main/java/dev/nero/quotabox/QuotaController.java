package dev.nero.quotabox;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
public class QuotaController {
    private final QuotaService service;

    public QuotaController(QuotaService service) {
        this.service = service;
    }

    public record Create(String name, Integer credits) {}
    public record Consume(UUID requestId, Integer units) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public QuotaService.Account create(@RequestBody Create request) {
        return service.create(request);
    }

    @GetMapping("/{id}")
    public QuotaService.Account account(@PathVariable UUID id) {
        return service.account(id);
    }

    @PostMapping("/{id}/uses")
    public QuotaService.Receipt consume(@PathVariable UUID id, @RequestBody Consume request) {
        return service.consume(id, request);
    }

    @GetMapping("/{id}/uses")
    public List<QuotaService.Receipt> history(@PathVariable UUID id) {
        return service.history(id);
    }
}
