package iuh.fit.nhom16.pcstore.cart.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Map;


@Getter



// dinh nghia exception cho gio hang
// ho tro backend xu ly loi nghiep vu mot cach thong nhat
// cung cap cho frontend day du thong tin la loi gi va xu ly
// nhu the nao
public class CartException extends RuntimeException {
    private final HttpStatus status;
    private final String errorCode;
    private final Map<String, Object> details;

    public CartException(HttpStatus status, String errorCode, String message) {
        this(status, errorCode, message, Map.of());
    }

    public CartException(HttpStatus status, String errorCode, String message, Map<String, Object> details) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
        this.details = details == null ? Map.of() : Map.copyOf(details);
    }
}
