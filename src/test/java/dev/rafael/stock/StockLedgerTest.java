package dev.rafael.stock;

import static dev.rafael.stock.StockRecords.Direction.IN;
import static dev.rafael.stock.StockRecords.Direction.OUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class StockLedgerTest {

    @Autowired MockMvc http;
    @Autowired ObjectMapper json;
    @Autowired StockService service;

    @Test
    void replayReturnsOriginalMovementAndDoesNotChangeBalanceAgain() throws Exception {
        var path = "/api/products/" + createProduct() + "/movements";
        var body = """
                {"direction":"IN","quantity":12}
                """;
        var first = http.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "receipt-01").content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value(12))
                .andReturn().getResponse();
        http.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "receipt-01").content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andExpect(content().json(first.getContentAsString()));
        http.perform(get(first.getHeader("Location"))).andExpect(status().isOk());
        http.perform(get(path)).andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void rejectsChangingThePayloadOfAnExistingKey() throws Exception {
        var path = "/api/products/" + createProduct() + "/movements";
        http.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "receipt").content("{\"direction\":\"IN\",\"quantity\":2}"))
                .andExpect(status().isCreated());
        http.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "receipt").content("{\"direction\":\"IN\",\"quantity\":3}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("key-reused"));
        http.perform(get(path)).andExpect(jsonPath("$.items[0].balanceAfter").value(2));
    }

    @Test
    void rejectsInvalidInputAndRequestsForUnknownProducts() throws Exception {
        http.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"sem espaço\",\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        http.perform(get("/api/products").param("limit", "0"))
                .andExpect(status().isBadRequest());
        http.perform(post("/api/products/" + createProduct() + "/movements")
                        .contentType(MediaType.APPLICATION_JSON).header("Idempotency-Key", "decimal")
                        .content("{\"direction\":\"IN\",\"quantity\":1.5}"))
                .andExpect(status().isBadRequest());
        http.perform(get("/api/products/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void skuIsUniqueRegardlessOfCase() throws Exception {
        var sku = "part-" + UUID.randomUUID().toString().substring(0, 12);
        var body = "{\"sku\":\"%s\",\"name\":\"Peça\"}";
        http.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(body.formatted(sku)))
                .andExpect(status().isCreated());
        http.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted(sku.toUpperCase(java.util.Locale.ROOT))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("duplicate-sku"));
    }

    @Test
    void concurrentWithdrawalsCannotOverdrawOrLeaveAnExtraMovement() throws Exception {
        var id = createProduct();
        service.register(id, "initial", IN, 10);
        var start = new CyclicBarrier(2);
        Callable<String> first = () -> withdraw(id, "withdrawal-1", start);
        Callable<String> second = () -> withdraw(id, "withdrawal-2", start);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.of(first, second), 15, TimeUnit.SECONDS);
            assertThat(List.of(results.get(0).get(), results.get(1).get()))
                    .containsExactlyInAnyOrder("accepted", "insufficient-stock");
        }
        assertThat(service.product(id).balance()).isEqualTo(3);
        assertThat(service.movements(id, 20, 0).items()).hasSize(2);
        assertThat(service.movements(id, 1, 0).hasNext()).isTrue();
    }

    private String withdraw(UUID id, String key, CyclicBarrier start) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            service.register(id, key, OUT, 7);
            return "accepted";
        } catch (StockProblem exception) {
            return exception.code;
        }
    }

    private UUID createProduct() throws Exception {
        var sku = "ITEM-" + UUID.randomUUID().toString().substring(0, 10);
        var response = http.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"%s\",\"name\":\"Caixa\"}".formatted(sku)))
                .andExpect(status().isCreated())
                .andReturn().getResponse();
        return UUID.fromString(json.readTree(response.getContentAsString()).get("id").asText());
    }
}
