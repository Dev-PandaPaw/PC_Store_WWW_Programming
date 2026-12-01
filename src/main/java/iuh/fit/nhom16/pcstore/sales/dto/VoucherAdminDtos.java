package iuh.fit.nhom16.pcstore.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;

public final class VoucherAdminDtos {
    private VoucherAdminDtos() {}

    public record Settings(
            @NotBlank @Size(max = 255) String description,
            @NotNull @DecimalMin("0.01") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
            BigDecimal discountValue,
            @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 0) BigDecimal minOrderSubtotal,
            @Positive @Digits(integer = 15, fraction = 0) BigDecimal maxDiscountAmount,
            @Positive Integer usageLimit,
            @NotNull @Positive Integer perUserLimit,
            @NotNull Boolean active,
            @NotNull Instant startsAt,
            @NotNull Instant expiresAt) {}

    public record CreateRequest(@NotBlank @Size(max = 50) String code, @NotNull @Valid Settings settings) {}

    public record UpdateRequest(@NotNull @PositiveOrZero Long version, @NotNull @Valid Settings settings) {}
}
