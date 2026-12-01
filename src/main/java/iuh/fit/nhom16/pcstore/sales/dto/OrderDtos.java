package iuh.fit.nhom16.pcstore.sales.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import iuh.fit.nhom16.pcstore.cart.dto.CartDtos.StrictIntegerDeserializer;
import iuh.fit.nhom16.pcstore.sales.model.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class OrderDtos {
    private OrderDtos() { }

    public enum PaymentMethod { COD, VNPAY }

    public enum ShippingMethod {
        EXPRESS,      // Vận chuyển nhanh toàn quốc
        INSTANT,      // Ship hỏa tốc 2h (nội thành TP.HCM & Hà Nội)
        STORE_PICKUP  // Nhận tại cửa hàng
    }

    public record Shipping(
            @NotBlank(message = "Họ và tên người nhận không được để trống.")
            @Size(min = 2, max = 100, message = "Họ tên người nhận phải từ 2 đến 100 ký tự.")
            String recipient,
            @NotBlank(message = "Số điện thoại nhận hàng không được để trống.")
            @Pattern(regexp = "(?:0[35789][0-9]{8}|\\+84[35789][0-9]{8})", message = "Số điện thoại nhận hàng không đúng định dạng Việt Nam (ví dụ: 0912345678).")
            String phone,
            @NotBlank(message = "Tỉnh / thành phố không được để trống.")
            @Size(max = 100, message = "Tên tỉnh / thành phố tối đa 100 ký tự.")
            String province,
            @NotBlank(message = "Phường / xã không được để trống.")
            @Size(max = 100, message = "Tên phường / xã tối đa 100 ký tự.")
            String ward,
            @NotBlank(message = "Địa chỉ nhận hàng không được để trống.")
            @Size(min = 2, max = 255, message = "Địa chỉ chi tiết (số nhà, tên đường) phải từ 2 đến 255 ký tự.")
            String addressLine,
            @NotBlank(message = "Quận / huyện không được để trống.")
            @Size(max = 100, message = "Tên quận / huyện tối đa 100 ký tự.")
            String district) {

        public Shipping(String recipient, String phone, String province, String ward, String addressLine) {
            this(recipient, phone, province, ward, addressLine, null);
        }

        public String address() {
            return addressLine.trim() + ", " + ward.trim()
                    + (district == null || district.isBlank() ? "" : ", " + district.trim()) + ", " + province.trim();
        }

        public String normalizedPhone() {
            return phone.startsWith("0") ? "+84" + phone.substring(1) : phone;
        }
    }

    public record QuoteRequest(
            @PositiveOrZero long cartVersion,
            @NotNull @Valid Shipping shipping,
            List<UUID> selectedProductIds,
            ShippingMethod shippingMethod,
            @Size(max = 50) String voucherCode,
            PaymentMethod paymentMethod,
            @Size(max = 20) List<@NotNull UUID> selectedPackIds,
            @Size(max = 100) @JsonDeserialize(contentUsing = StrictIntegerDeserializer.class)
            Map<@NotNull UUID, @NotNull @Min(1) @Max(99) Integer> selectedProductQuantities,
            @Size(max = 20) @JsonDeserialize(contentUsing = StrictIntegerDeserializer.class)
            Map<@NotNull UUID, @NotNull @Min(1) @Max(99) Integer> selectedPackQuantities,
            UUID replacesQuoteId) {

        public QuoteRequest(long cartVersion, Shipping shipping, List<UUID> selectedProductIds,
                            ShippingMethod shippingMethod, String voucherCode, PaymentMethod paymentMethod,
                            List<UUID> selectedPackIds, Map<UUID, Integer> selectedProductQuantities,
                            Map<UUID, Integer> selectedPackQuantities) {
            this(cartVersion, shipping, selectedProductIds, shippingMethod, voucherCode, paymentMethod,
                    selectedPackIds, selectedProductQuantities, selectedPackQuantities, null);
        }

        public QuoteRequest(long cartVersion, Shipping shipping, List<UUID> selectedProductIds,
                            ShippingMethod shippingMethod, String voucherCode, PaymentMethod paymentMethod,
                            List<UUID> selectedPackIds, Map<UUID, Integer> selectedProductQuantities) {
            this(cartVersion, shipping, selectedProductIds, shippingMethod, voucherCode, paymentMethod,
                    selectedPackIds, selectedProductQuantities, null);
        }

        public QuoteRequest(long cartVersion, Shipping shipping, List<UUID> selectedProductIds,
                            ShippingMethod shippingMethod, String voucherCode, PaymentMethod paymentMethod,
                            List<UUID> selectedPackIds) {
            this(cartVersion, shipping, selectedProductIds, shippingMethod, voucherCode, paymentMethod,
                    selectedPackIds, null);
        }

        public QuoteRequest(long cartVersion, Shipping shipping, List<UUID> selectedProductIds,
                            ShippingMethod shippingMethod, String voucherCode, PaymentMethod paymentMethod) {
            this(cartVersion, shipping, selectedProductIds, shippingMethod, voucherCode, paymentMethod, null);
        }

        public QuoteRequest(long cartVersion, Shipping shipping) {
            this(cartVersion, shipping, null, ShippingMethod.EXPRESS, null, PaymentMethod.COD);
        }

        public ShippingMethod resolvedShippingMethod() {
            return shippingMethod == null ? ShippingMethod.EXPRESS : shippingMethod;
        }

        public PaymentMethod resolvedPaymentMethod() {
            return paymentMethod == null ? PaymentMethod.COD : paymentMethod;
        }

        public String normalizedVoucherCode() {
            if (voucherCode == null || voucherCode.isBlank()) return null;
            return voucherCode.trim().toUpperCase(Locale.ROOT);
        }
    }

    public record PlaceRequest(@NotNull UUID quoteId, @NotNull PaymentMethod paymentMethod) { }

    public record TransitionRequest(
            @PositiveOrZero long version,
            @NotNull OrderStatus status,
            @NotBlank @Size(max = 500) String reason) { }

    public record QuantityRequest(
            @PositiveOrZero long version,
            @Min(1) @Max(99) int quantity,
            @NotBlank @Size(max = 500) String reason) { }

    public record Line(
            UUID productId,
            String name,
            String sku,
            BigDecimal unitPrice,
            int quantity,
            int warrantyMonths) {

        @JsonProperty
        public BigDecimal subtotal() {
            return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(0, RoundingMode.HALF_UP);
        }
    }

    public record VoucherRuleSnapshot(
            String code,
            String discountType,
            BigDecimal discountValue,
            BigDecimal minOrderSubtotal,
            BigDecimal maxDiscountAmount) {

        public boolean isEligible(BigDecimal subtotal) {
            if (code == null || discountType == null || discountValue == null) return false;
            BigDecimal min = minOrderSubtotal == null ? BigDecimal.ZERO : minOrderSubtotal;
            return subtotal != null && subtotal.compareTo(min) >= 0;
        }

        public BigDecimal calculateDiscount(BigDecimal subtotal) {
            if (!isEligible(subtotal)) {
                return BigDecimal.ZERO;
            }
            BigDecimal raw;
            if ("PERCENT".equalsIgnoreCase(discountType)) {
                raw = subtotal.multiply(discountValue)
                        .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
                if (maxDiscountAmount != null && raw.compareTo(maxDiscountAmount) > 0) {
                    raw = maxDiscountAmount.setScale(0, RoundingMode.HALF_UP);
                }
            } else {
                raw = discountValue.setScale(0, RoundingMode.HALF_UP);
            }
            // Merchandise voucher discount never exceeds merchandise subtotal and is never negative
            return raw.min(subtotal).max(BigDecimal.ZERO);
        }
    }

    public record PricingBreakdown(
            BigDecimal subtotal,
            BigDecimal shippingFee,
            BigDecimal taxAmount,
            String voucherCode,
            BigDecimal discountAmount,
            BigDecimal total) {

        public static PricingBreakdown of(BigDecimal subtotal, BigDecimal shippingFee,
                                          BigDecimal taxAmount, String voucherCode, BigDecimal discountAmount) {
            BigDecimal sub = normalizeMoney(subtotal);
            BigDecimal ship = normalizeMoney(shippingFee);
            BigDecimal tax = normalizeMoney(taxAmount);
            BigDecimal cappedDiscount = normalizeMoney(discountAmount).min(sub).max(BigDecimal.ZERO);
            String effectiveCode = (voucherCode == null || voucherCode.isBlank() || cappedDiscount.signum() == 0)
                    ? null
                    : voucherCode;
            BigDecimal grand = sub.add(ship).add(tax).subtract(cappedDiscount).max(BigDecimal.ZERO);
            return new PricingBreakdown(sub, ship, tax, effectiveCode, cappedDiscount, grand);
        }

        private static BigDecimal normalizeMoney(BigDecimal value) {
            return value == null ? BigDecimal.ZERO : value.setScale(0, RoundingMode.HALF_UP);
        }
    }

    public record Quote(
            UUID id,
            UUID customerId,
            long cartVersion,
            String recipient,
            String phone,
            String address,
            Integer provinceCode,
            Integer districtCode,
            Integer wardCode,
            ShippingMethod shippingMethod,
            PaymentMethod paymentMethod,
            Instant expiresAt,
            List<Line> items,
            BigDecimal subtotal,
            BigDecimal shippingFee,
            BigDecimal taxAmount,
            String voucherCode,
            VoucherRuleSnapshot voucherRule,
            BigDecimal discountAmount,
            BigDecimal total,
            Map<UUID, List<UUID>> selectedPacks,
            @JsonIgnore Map<UUID, Integer> cartProductDeductions) {

        public Quote(UUID id, UUID customerId, long cartVersion, String recipient, String phone,
                     String address, Integer provinceCode, Integer districtCode, Integer wardCode,
                     ShippingMethod shippingMethod, PaymentMethod paymentMethod, Instant expiresAt,
                     List<Line> items, BigDecimal subtotal, BigDecimal shippingFee, BigDecimal taxAmount,
                     String voucherCode, VoucherRuleSnapshot voucherRule, BigDecimal discountAmount, BigDecimal total,
                     Map<UUID, List<UUID>> selectedPacks) {
            this(id, customerId, cartVersion, recipient, phone, address, provinceCode, districtCode, wardCode,
                    shippingMethod, paymentMethod, expiresAt, items, subtotal, shippingFee, taxAmount,
                    voucherCode, voucherRule, discountAmount, total, selectedPacks, null);
        }

        public Quote(UUID id, UUID customerId, long cartVersion, String recipient, String phone,
                     String address, Integer provinceCode, Integer districtCode, Integer wardCode,
                     ShippingMethod shippingMethod, PaymentMethod paymentMethod, Instant expiresAt,
                     List<Line> items, BigDecimal subtotal, BigDecimal shippingFee, BigDecimal taxAmount,
                     String voucherCode, VoucherRuleSnapshot voucherRule, BigDecimal discountAmount, BigDecimal total) {
            this(id, customerId, cartVersion, recipient, phone, address, provinceCode, districtCode, wardCode,
                    shippingMethod, paymentMethod, expiresAt, items, subtotal, shippingFee, taxAmount,
                    voucherCode, voucherRule, discountAmount, total, Map.of());
        }

        public Quote(UUID id, UUID customerId, long cartVersion, String recipient, String phone,
                     String address, Instant expiresAt, List<Line> items, BigDecimal shippingFee) {
            this(
                    id,
                    customerId,
                    cartVersion,
                    recipient,
                    phone,
                    address,
                    79,
                    760,
                    26734,
                    ShippingMethod.EXPRESS,
                    PaymentMethod.COD,
                    expiresAt,
                    items,
                    items.stream().map(Line::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add),
                    shippingFee,
                    BigDecimal.ZERO,
                    null,
                    null,
                    BigDecimal.ZERO,
                    items.stream().map(Line::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add).add(shippingFee));
        }
    }

    public record OrderSummary(
            UUID id,
            String code,
            String recipient,
            String phone,
            String address,
            ShippingMethod shippingMethod,
            PaymentMethod paymentMethod,
            OrderStatus status,
            String paymentStatus,
            long version,
            Instant expiresAt,
            Instant createdAt,
            BigDecimal total) { }

    public record OrderSummaryPage(List<OrderSummary> items, boolean hasNext) { }

    public record CheckoutDraft(Quote quote, QuoteRequest request) { }

    public record CheckoutDraftSummary(UUID id, String recipient, Instant expiresAt, BigDecimal total, boolean expired) { }

    public record CheckoutDraftPage(List<CheckoutDraftSummary> items, boolean hasNext) { }

    public record Order(
            UUID id,
            String code,
            UUID customerId,
            String email,
            String recipient,
            String phone,
            String address,
            Integer provinceCode,
            Integer districtCode,
            Integer wardCode,
            ShippingMethod shippingMethod,
            PaymentMethod paymentMethod,
            OrderStatus status,
            String paymentStatus,
            String reservationStatus,
            long version,
            Instant expiresAt,
            Instant createdAt,
            Instant deliveredAt,
            BigDecimal subtotal,
            BigDecimal shippingFee,
            BigDecimal taxAmount,
            String voucherCode,
            VoucherRuleSnapshot voucherRule,
            BigDecimal discountAmount,
            BigDecimal total,
            List<Line> items,
            List<History> history) {

        public Order(UUID id, String code, UUID customerId, String email, String recipient, String phone,
                     String address, Integer provinceCode, Integer districtCode, Integer wardCode,
                     ShippingMethod shippingMethod, PaymentMethod paymentMethod, OrderStatus status,
                     String paymentStatus, String reservationStatus, long version, Instant expiresAt,
                     Instant createdAt, BigDecimal subtotal, BigDecimal shippingFee, BigDecimal taxAmount,
                     String voucherCode, VoucherRuleSnapshot voucherRule, BigDecimal discountAmount,
                     BigDecimal total, List<Line> items, List<History> history) {
            this(id, code, customerId, email, recipient, phone, address, provinceCode, districtCode, wardCode,
                    shippingMethod, paymentMethod, status, paymentStatus, reservationStatus, version, expiresAt,
                    createdAt, null, subtotal, shippingFee, taxAmount, voucherCode, voucherRule, discountAmount,
                    total, items, history);
        }

        public Order(UUID id, String code, UUID customerId, String email, String recipient, String phone,
                     String address, PaymentMethod paymentMethod, OrderStatus status, String paymentStatus,
                     String reservationStatus, long version, Instant expiresAt, Instant createdAt,
                     BigDecimal shippingFee, BigDecimal total, List<Line> items, List<History> history) {
            this(
                    id,
                    code,
                    customerId,
                    email,
                    recipient,
                    phone,
                    address,
                    79,
                    760,
                    26734,
                    ShippingMethod.EXPRESS,
                    paymentMethod,
                    status,
                    paymentStatus,
                    reservationStatus,
                    version,
                    expiresAt,
                    createdAt,
                    null,
                    items.stream().map(Line::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add),
                    shippingFee,
                    BigDecimal.ZERO,
                    null,
                    null,
                    BigDecimal.ZERO,
                    total,
                    items,
                    history);
        }
    }

    public record History(String fromStatus, String toStatus, UUID actorId, String reason, Instant createdAt) { }

    public record Account(
            UUID id,
            String name,
            String email,
            String phone,
            boolean phoneVerified,
            List<String> roles,
            String recipientName,
            String shippingPhone,
            String province,
            String district,
            String ward,
            String addressLine) {
        public Account(UUID id, String name, String email, String phone, boolean phoneVerified, List<String> roles) {
            this(id, name, email, phone, phoneVerified, roles, null, null, null, null, null, null);
        }
    }

    public record VoucherView(
            String code,
            String description,
            String discountType,
            BigDecimal discountValue,
            BigDecimal minOrderSubtotal,
            BigDecimal maxDiscountAmount,
            Instant expiresAt) { }

    public record ShippingOptionView(
            ShippingMethod method,
            String label,
            String description,
            BigDecimal fee,
            boolean available,
            String unavailableReason) { }
}
