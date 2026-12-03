package dev.rafael.stock;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

final class StockRecords {

    private StockRecords() {
    }

    record Product(UUID id, String sku, String name, int balance) {
    }

    enum Direction { IN, OUT }

    record Movement(UUID id, UUID productId, Direction direction, int quantity,
                    int balanceAfter, OffsetDateTime createdAt) {
    }

    record MovementResult(Movement movement, boolean replay) {
    }

    record Page<T>(List<T> items, int limit, int offset, boolean hasNext) {

        static <T> Page<T> of(List<T> rows, int limit, int offset) {
            return new Page<>(List.copyOf(rows.subList(0, Math.min(limit, rows.size()))),
                    limit, offset, rows.size() > limit);
        }
    }
}
