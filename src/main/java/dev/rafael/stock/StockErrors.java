package dev.rafael.stock;

import java.net.URI;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class StockErrors {

    @ExceptionHandler(StockProblem.class)
    ProblemDetail domainError(StockProblem exception) {
        var detail = ProblemDetail.forStatusAndDetail(exception.status, exception.getMessage());
        detail.setType(URI.create("urn:stock-ledger:" + exception.code));
        detail.setProperty("code", exception.code);
        return detail;
    }
}
