package dev.nero.quotabox;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:quota_test;DB_CLOSE_DELAY=-1")
class QuotaTest {
    @Autowired TestRestTemplate http;

    String create(int credits) {
        var response = http.postForEntity("/api/accounts", Map.of("name", "Demo account", "credits", credits), Map.class);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return "/api/accounts/" + response.getBody().get("id");
    }

    int use(String path, UUID request, int units) {
        return http.postForEntity(path + "/uses", Map.of("requestId", request, "units", units), Map.class)
                .getStatusCode().value();
    }

    @Test void lifecycleAndStableReceipt() {
        String path = create(10);
        UUID first = UUID.randomUUID();
        assertThat(use(path, first, 3)).isEqualTo(200);
        assertThat(use(path, UUID.randomUUID(), 2)).isEqualTo(200);
        var replay = http.postForEntity(path + "/uses", Map.of("requestId", first, "units", 3), Map.class);
        assertThat(replay.getBody()).containsEntry("balanceAfter", 7);
        assertThat(http.getForObject(path, Map.class)).containsEntry("balance", 5);
        assertThat(http.getForObject(path + "/uses", List.class)).hasSize(2);
    }

    @Test void changedRetryAndOverdraftDoNotWrite() {
        String path = create(4);
        UUID request = UUID.randomUUID();
        assertThat(use(path, request, 3)).isEqualTo(200);
        assertThat(use(path, request, 4)).isEqualTo(409);
        assertThat(use(path, UUID.randomUUID(), 2)).isEqualTo(409);
        assertThat(http.getForObject(path, Map.class)).containsEntry("balance", 1);
        assertThat(http.getForObject(path + "/uses", List.class)).hasSize(1);
    }

    @Test void parallelRequestsCannotOverspend() {
        String path = create(3);
        var calls = IntStream.range(0, 8).mapToObj(i ->
                CompletableFuture.supplyAsync(() -> use(path, UUID.randomUUID(), 1))).toList();
        assertThat(calls.stream().map(CompletableFuture::join).toList())
                .containsExactlyInAnyOrder(200, 200, 200, 409, 409, 409, 409, 409);
        assertThat(http.getForObject(path, Map.class)).containsEntry("balance", 0);
        assertThat(http.getForObject(path + "/uses", List.class)).hasSize(3);
    }

    @Test void parallelRetriesChargeOnce() {
        String path = create(10);
        UUID request = UUID.randomUUID();
        var calls = IntStream.range(0, 8).mapToObj(i ->
                CompletableFuture.supplyAsync(() -> use(path, request, 3))).toList();
        assertThat(calls.stream().map(CompletableFuture::join).toList()).containsOnly(200);
        assertThat(http.getForObject(path, Map.class)).containsEntry("balance", 7);
        assertThat(http.getForObject(path + "/uses", List.class)).hasSize(1);
    }

    @Test void invalidInputAndMissingAccount() {
        assertThat(http.postForEntity("/api/accounts", Map.of("name", " ", "credits", 1), Map.class)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(http.postForEntity("/api/accounts", Map.of("name", "Demo", "credits", 1.5), Map.class)
                .getStatusCode().value()).isEqualTo(400);
        String path = create(10);
        assertThat(use(path, UUID.randomUUID(), 0)).isEqualTo(400);
        assertThat(http.postForEntity(path + "/uses", Map.of("units", 1), Map.class)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(use("/api/accounts/" + UUID.randomUUID(), UUID.randomUUID(), 1)).isEqualTo(404);
        assertThat(http.getForObject(path + "/uses", List.class)).isEmpty();
    }
}
