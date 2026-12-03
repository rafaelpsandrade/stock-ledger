package dev.rafael.stock;

import static dev.rafael.stock.StockRecords.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products")
class StockController {

    private final StockService service;

    StockController(StockService service) {
        this.service = service;
    }

    record CreateProduct(@NotBlank @Pattern(regexp = "[a-zA-Z0-9._-]{1,32}") String sku,
                         @NotBlank @Size(max = 120) String name) {
    }

    record CreateMovement(@NotNull Direction direction, @NotNull @Positive Integer quantity) {
    }

    @PostMapping
    ResponseEntity<Product> create(@Valid @RequestBody CreateProduct request) {
        var product = service.createProduct(request.sku(), request.name());
        return ResponseEntity.created(URI.create("/api/products/" + product.id())).body(product);
    }

    @GetMapping
    Page<Product> list(@RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit,
                       @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return service.products(limit, offset);
    }

    @GetMapping("/{id}")
    Product product(@PathVariable UUID id) {
        return service.product(id);
    }

    @PostMapping("/{id}/movements")
    ResponseEntity<Movement> movement(@PathVariable UUID id, @Valid @RequestBody CreateMovement request,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._-]{1,64}") String key) {
        var result = service.register(id, key, request.direction(), request.quantity());
        var body = result.movement();
        if (result.replay()) {
            return ResponseEntity.ok().header("Idempotency-Replayed", "true").body(body);
        }
        return ResponseEntity.created(URI.create("/api/products/" + id + "/movements/" + body.id())).body(body);
    }

    @GetMapping("/{id}/movements")
    Page<Movement> history(@PathVariable UUID id,
                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit,
                           @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return service.movements(id, limit, offset);
    }

    @GetMapping("/{id}/movements/{movementId}")
    Movement movement(@PathVariable UUID id, @PathVariable UUID movementId) {
        return service.movement(id, movementId);
    }
}
