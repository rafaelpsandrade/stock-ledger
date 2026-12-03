package dev.rafael.stock;

import static dev.rafael.stock.StockRecords.*;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class StockService {

    private final StockRepository repository;

    StockService(StockRepository repository) {
        this.repository = repository;
    }

    Product createProduct(String sku, String name) {
        var product = new Product(UUID.randomUUID(), sku.toUpperCase(Locale.ROOT), name.strip(), 0);
        try {
            repository.insertProduct(product);
        } catch (DuplicateKeyException exception) {
            throw StockProblem.conflict("duplicate-sku", "Já existe um produto com este SKU.");
        }
        return product;
    }

    Product product(UUID id) {
        return repository.product(id).orElseThrow(() -> StockProblem.missing("Produto"));
    }

    Page<Product> products(int limit, int offset) {
        return Page.of(repository.products(limit + 1, offset), limit, offset);
    }

    Page<Movement> movements(UUID productId, int limit, int offset) {
        product(productId);
        return Page.of(repository.movements(productId, limit + 1, offset), limit, offset);
    }

    Movement movement(UUID productId, UUID movementId) {
        return repository.movement(productId, movementId)
                .orElseThrow(() -> StockProblem.missing("Movimentação"));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MovementResult register(UUID productId, String key, Direction direction, int quantity) {
        var product = repository.lockProduct(productId)
                .orElseThrow(() -> StockProblem.missing("Produto"));

        var previous = repository.previousRequest(productId, key);
        if (previous.isPresent()) {
            var movement = previous.get();
            if (movement.direction() != direction || movement.quantity() != quantity) {
                throw StockProblem.conflict("key-reused", "Esta chave já foi usada com outros dados.");
            }
            return new MovementResult(movement, true);
        }

        long nextBalance = product.balance() + (direction == Direction.IN ? (long) quantity : -(long) quantity);
        if (nextBalance < 0) {
            throw StockProblem.conflict("insufficient-stock", "O saldo não cobre a retirada.");
        }
        if (nextBalance > Integer.MAX_VALUE) {
            throw StockProblem.conflict("balance-limit", "A movimentação ultrapassa o limite do saldo.");
        }

        var movement = new Movement(UUID.randomUUID(), productId, direction, quantity, (int) nextBalance,
                OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
        repository.updateBalance(productId, movement.balanceAfter());
        repository.insertMovement(movement, key);
        return new MovementResult(movement, false);
    }
}
