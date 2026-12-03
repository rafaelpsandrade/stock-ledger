package dev.rafael.stock;

import static dev.rafael.stock.StockRecords.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
class StockRepository {

    private static final RowMapper<Product> PRODUCT = (row, index) -> new Product(
            row.getObject("id", UUID.class), row.getString("sku"),
            row.getString("name"), row.getInt("balance"));

    private static final RowMapper<Movement> MOVEMENT = (row, index) -> new Movement(
            row.getObject("id", UUID.class), row.getObject("product_id", UUID.class),
            Direction.valueOf(row.getString("direction")), row.getInt("quantity"),
            row.getInt("balance_after"), row.getObject("created_at", OffsetDateTime.class));

    private final JdbcTemplate jdbc;

    StockRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void insertProduct(Product product) {
        jdbc.update("INSERT INTO products (id, sku, name, balance) VALUES (?, ?, ?, ?)",
                product.id(), product.sku(), product.name(), product.balance());
    }

    List<Product> products(int limit, int offset) {
        return jdbc.query("SELECT * FROM products ORDER BY sku LIMIT ? OFFSET ?", PRODUCT, limit, offset);
    }

    Optional<Product> product(UUID id) {
        return jdbc.query("SELECT * FROM products WHERE id = ?", PRODUCT, id).stream().findFirst();
    }

    Optional<Product> lockProduct(UUID id) {
        return jdbc.query("SELECT * FROM products WHERE id = ? FOR UPDATE", PRODUCT, id)
                .stream().findFirst();
    }

    void updateBalance(UUID id, int balance) {
        jdbc.update("UPDATE products SET balance = ? WHERE id = ?", balance, id);
    }

    Optional<Movement> previousRequest(UUID productId, String key) {
        return jdbc.query("SELECT * FROM movements WHERE product_id = ? AND client_key = ?",
                MOVEMENT, productId, key).stream().findFirst();
    }

    void insertMovement(Movement movement, String key) {
        jdbc.update("""
                INSERT INTO movements
                    (id, product_id, client_key, direction, quantity, balance_after, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, movement.id(), movement.productId(), key, movement.direction().name(),
                movement.quantity(), movement.balanceAfter(), movement.createdAt());
    }

    List<Movement> movements(UUID productId, int limit, int offset) {
        return jdbc.query("""
                SELECT * FROM movements WHERE product_id = ?
                ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                """, MOVEMENT, productId, limit, offset);
    }

    Optional<Movement> movement(UUID productId, UUID movementId) {
        return jdbc.query("SELECT * FROM movements WHERE product_id = ? AND id = ?",
                MOVEMENT, productId, movementId).stream().findFirst();
    }
}
