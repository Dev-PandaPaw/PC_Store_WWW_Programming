package iuh.fit.nhom16.pcstore.configuration.web;

import org.springframework.http.ProblemDetail;
import org.springframework.http.HttpStatus;
import iuh.fit.nhom16.pcstore.catalog.domain.CatalogConflictException;
import iuh.fit.nhom16.pcstore.catalog.domain.CatalogNotFoundException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import iuh.fit.nhom16.pcstore.cart.exception.CartException;

@RestControllerAdvice
public class RestExceptionHandler {
    // Multipart limits can be raised before a controller is selected, so scoped AI advice cannot handle them.
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public org.springframework.http.ResponseEntity<?> oversizedUpload(
            org.springframework.web.multipart.MaxUploadSizeExceededException error,
            jakarta.servlet.http.HttpServletRequest request
    ) {
        if (request != null && request.getRequestURI().startsWith("/api/warranties")) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    org.springframework.http.HttpStatusCode.valueOf(413),
                    "Kích thước ảnh minh họa tối đa 5 MB.");
            problem.setTitle("Warranty image upload failed");
            problem.setProperty("errorCode", "WARRANTY_IMAGE_TOO_LARGE");
            return org.springframework.http.ResponseEntity.status(413).body(problem);
        }
        return org.springframework.http.ResponseEntity.status(413).body(Map.of("error",Map.of(
                "code","ATTACHMENT_TOO_LARGE","message","File tải lên quá lớn. File thông số trong chat tối đa 5 MB.")));
    }
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RestExceptionHandler.class);

    @ExceptionHandler(iuh.fit.nhom16.pcstore.sales.exception.OrderException.class)
    public ProblemDetail handleOrderException(iuh.fit.nhom16.pcstore.sales.exception.OrderException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.status(), ex.getMessage());
        problem.setTitle("Order request failed");
        problem.setProperty("errorCode", ex.code());
        ex.details().forEach(problem::setProperty);
        return problem;
    }

    @ExceptionHandler(org.springframework.dao.TransientDataAccessException.class)
    public ProblemDetail handleTransientDatabaseFailure(org.springframework.dao.TransientDataAccessException ex) {
        log.warn("Transient database / lock failure: {}", ex.getClass().getSimpleName());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, "Hệ thống đang xử lý nhiều giao dịch đồng thời. Vui lòng thử lại trong giây lát.");
        problem.setTitle("Database Temporarily Busy");
        problem.setProperty("errorCode", "DATABASE_BUSY");
        return problem;
    }

    @ExceptionHandler({org.springframework.dao.ConcurrencyFailureException.class,
                       org.springframework.dao.DataIntegrityViolationException.class})
    public ProblemDetail handleConflict(Exception ex) {
        Throwable cause = ex;
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        String sqlState = cause instanceof java.sql.SQLException sql ? sql.getSQLState() : "n/a";
        log.warn("Database conflict: type={}, SQLState={}", ex.getClass().getSimpleName(), sqlState);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Dữ liệu đã thay đổi. Hãy tải lại và thử lại.");
        problem.setProperty("errorCode", "DATA_CONFLICT");
        return problem;
    }

    @ExceptionHandler({org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
                       org.springframework.http.converter.HttpMessageNotReadableException.class,
                       org.springframework.web.bind.MissingRequestHeaderException.class})
    public ProblemDetail handleMalformedRequest(Exception ex) {
        Throwable cause = ex.getCause();
        if (cause instanceof tools.jackson.databind.DatabindException databind) {
            boolean quantityError = databind.getPath().stream()
                    .anyMatch(ref -> "quantity".equals(ref.getPropertyName()));
            if (quantityError) {
                ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                        HttpStatus.BAD_REQUEST, "Số lượng phải là số nguyên từ 1 đến 99, không chấp nhận số thập phân.");
                problem.setType(URI.create("urn:problem-type:cart-invalid-quantity"));
                problem.setTitle("Validation Failed");
                problem.setProperty("errorCode", "CART_INVALID_QUANTITY");
                return problem;
            }
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Dữ liệu đầu vào không hợp lệ.");
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ProblemDetail handleNotFound(Exception ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Không tìm thấy tài nguyên.");
    }

    @ExceptionHandler(CartException.class)
    public ProblemDetail handleCartException(CartException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        problem.setType(URI.create("urn:problem-type:" + ex.getErrorCode().toLowerCase().replace('_', '-')));
        problem.setTitle("Cart request failed");
        problem.setProperty("errorCode", ex.getErrorCode());
        ex.getDetails().forEach(problem::setProperty);
        return problem;
    }

    @ExceptionHandler(CatalogNotFoundException.class)
    public ProblemDetail handleCatalogNotFound(CatalogNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Resource Not Found");
        return problem;
    }

    @ExceptionHandler(CatalogConflictException.class)
    public ProblemDetail handleCatalogConflict(CatalogConflictException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Catalog Conflict");
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationException(MethodArgumentNotValidException ex) {
        String detail = "Dữ liệu đầu vào không hợp lệ";
        String firstMessage = null;
        Map<String, String> errors = new HashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            String msg = fieldError.getDefaultMessage();
            errors.put(fieldError.getField(), msg);
            if ("quantity".equals(fieldError.getField())) {
                detail = "Số lượng phải là số nguyên từ 1 đến 99.";
            } else if (firstMessage == null && msg != null && !msg.isBlank()) {
                firstMessage = msg;
            }
        }
        if (!errors.containsKey("quantity") && firstMessage != null) {
            detail = firstMessage;
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problem.setType(URI.create("urn:problem-type:validation-error"));
        problem.setTitle("Validation Failed");
        if (errors.containsKey("quantity")) {
            problem.setProperty("errorCode", "CART_INVALID_QUANTITY");
        }
        problem.setProperty("invalidParams", errors);
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setType(URI.create("urn:problem-type:bad-request"));
        problem.setTitle("Yêu cầu không hợp lệ");
        return problem;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail handleResponseStatusException(ResponseStatusException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.getStatusCode(), ex.getReason() != null ? ex.getReason() : ex.getMessage());
        problem.setTitle("Yêu cầu không thành công");
        return problem;
    }

    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(jakarta.validation.ConstraintViolationException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Tham số truy vấn không hợp lệ.");
        problem.setType(URI.create("urn:problem-type:validation-error"));
        problem.setTitle("Validation Failed");
        problem.setProperty("errorCode", "VALIDATION_ERROR");
        return problem;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGenericException(Exception ex) {
        log.error("Unhandled internal exception", ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Đã có lỗi hệ thống xảy ra");
        problem.setType(URI.create("urn:problem-type:internal-error"));
        problem.setTitle("Internal Server Error");
        return problem;
    }
}
