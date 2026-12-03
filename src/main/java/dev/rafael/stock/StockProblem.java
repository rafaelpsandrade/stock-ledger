package dev.rafael.stock;

import org.springframework.http.HttpStatus;

final class StockProblem extends RuntimeException {

    final HttpStatus status;
    final String code;

    private StockProblem(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    static StockProblem missing(String resource) {
        return new StockProblem(HttpStatus.NOT_FOUND, "not-found", resource + " não encontrado.");
    }

    static StockProblem conflict(String code, String message) {
        return new StockProblem(HttpStatus.CONFLICT, code, message);
    }
}
