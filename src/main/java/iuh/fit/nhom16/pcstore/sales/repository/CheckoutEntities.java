package iuh.fit.nhom16.pcstore.sales.repository;

import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.*;
import iuh.fit.nhom16.pcstore.sales.model.OrderStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Persistence mappings for the active sales_* checkout tables, separate from legacy orders. */
public final class CheckoutEntities {
    private CheckoutEntities() { }

    @MappedSuperclass
    public abstract static class Snapshot {
        @Id UUID id;
        @Column(name = "customer_id", nullable = false) UUID customerId;
        String recipient;
        String phone;
        String address;
        @Column(name = "province_code") Integer provinceCode;
        @Column(name = "district_code") Integer districtCode;
        @Column(name = "ward_code") Integer wardCode;
        @Enumerated(EnumType.STRING) @Column(name = "shipping_method") ShippingMethod shippingMethod;
        @Enumerated(EnumType.STRING) @Column(name = "payment_method") PaymentMethod paymentMethod;
        @Column(precision = 19, scale = 2) BigDecimal subtotal;
        @Column(name = "shipping_fee", precision = 19, scale = 2) BigDecimal shippingFee;
        @Column(name = "tax_amount", precision = 19, scale = 2) BigDecimal taxAmount;
        @Column(name = "voucher_code") String voucherCode;
        @Column(name = "voucher_discount_type") String voucherDiscountType;
        @Column(name = "voucher_discount_value", precision = 19, scale = 2) BigDecimal voucherDiscountValue;
        @Column(name = "voucher_min_subtotal", precision = 19, scale = 2) BigDecimal voucherMinSubtotal;
        @Column(name = "voucher_max_discount", precision = 19, scale = 2) BigDecimal voucherMaxDiscount;
        @Column(name = "discount_amount", precision = 19, scale = 2) BigDecimal discountAmount;
        @Column(precision = 19, scale = 2) BigDecimal total;
        @Column(name = "expires_at") Instant expiresAt;

        void copy(Quote quote) {
            customerId = quote.customerId(); recipient = quote.recipient(); phone = quote.phone();
            address = quote.address(); provinceCode = quote.provinceCode(); districtCode = quote.districtCode();
            wardCode = quote.wardCode();
            shippingMethod = quote.shippingMethod() == null ? ShippingMethod.EXPRESS : quote.shippingMethod();
            paymentMethod = quote.paymentMethod() == null ? PaymentMethod.COD : quote.paymentMethod();
            subtotal = quote.subtotal(); shippingFee = quote.shippingFee();
            taxAmount = quote.taxAmount() == null ? BigDecimal.ZERO : quote.taxAmount();
            discountAmount = quote.discountAmount() == null ? BigDecimal.ZERO : quote.discountAmount();
            total = quote.total(); expiresAt = quote.expiresAt();
            setVoucher(quote.voucherCode(), quote.voucherRule());
        }

        void setVoucher(String code, VoucherRuleSnapshot rule) {
            voucherCode = code;
            voucherDiscountType = rule == null ? null : rule.discountType();
            voucherDiscountValue = rule == null ? null : rule.discountValue();
            voucherMinSubtotal = rule == null ? null : rule.minOrderSubtotal();
            voucherMaxDiscount = rule == null ? null : rule.maxDiscountAmount();
        }

        VoucherRuleSnapshot voucherRule() {
            return voucherCode == null || voucherDiscountType == null ? null : new VoucherRuleSnapshot(
                    voucherCode, voucherDiscountType, voucherDiscountValue, voucherMinSubtotal, voucherMaxDiscount);
        }
    }

    @Embeddable
    public static class Item {
        @Column(name = "product_id", nullable = false) UUID productId;
        String name;
        String sku;
        @Column(name = "unit_price", precision = 19, scale = 2) BigDecimal unitPrice;
        int quantity;
        @Column(name = "warranty_months") int warrantyMonths;
        @Column(name = "line_total", precision = 19, scale = 2) BigDecimal lineTotal;
        public Item() { }
        Item(Line line) {
            productId = line.productId(); name = line.name(); sku = line.sku(); unitPrice = line.unitPrice();
            quantity = line.quantity(); warrantyMonths = line.warrantyMonths(); lineTotal = line.subtotal();
        }
        Line view() { return new Line(productId, name, sku, unitPrice, quantity, warrantyMonths); }
    }

    @Entity(name = "CheckoutQuote") @Table(name = "sales_quotes")
    public static class QuoteEntity extends Snapshot {
        private static final ObjectMapper JSON = new ObjectMapper();
        private static final TypeReference<Map<UUID, List<UUID>>> PACKS_TYPE = new TypeReference<>() {};
        private static final TypeReference<Map<UUID, Integer>> DEDUCTIONS_TYPE = new TypeReference<>() {};
        @Column(name = "cart_version") long cartVersion;
        @Column(name = "custom_pc_packs", columnDefinition = "text", nullable = false) String customPcPacks = "{}";
        @Column(name = "cart_product_deductions", columnDefinition = "text") String cartProductDeductions;
        @Column(name = "draft_request", columnDefinition = "text") String draftRequest;
        boolean consumed;
        boolean superseded;
        @ElementCollection
        @CollectionTable(name = "sales_quote_items", joinColumns = @JoinColumn(name = "quote_id"))
        @OrderBy("productId ASC") List<Item> items = new ArrayList<>();
        public QuoteEntity() { }
        QuoteEntity(Quote quote) {
            id = quote.id(); copy(quote); cartVersion = quote.cartVersion();
            customPcPacks = JSON.writeValueAsString(quote.selectedPacks());
            cartProductDeductions = quote.cartProductDeductions() == null
                    ? null : JSON.writeValueAsString(quote.cartProductDeductions());
            quote.items().forEach(line -> items.add(new Item(line)));
        }
        Quote view() {
            return new Quote(id, customerId, cartVersion, recipient, phone, address, provinceCode, districtCode,
                    wardCode, shippingMethod, paymentMethod, expiresAt, items.stream().map(Item::view).toList(),
                    subtotal, shippingFee, taxAmount, voucherCode, voucherRule(), discountAmount, total,
                    JSON.readValue(customPcPacks, PACKS_TYPE),
                    cartProductDeductions == null ? null : JSON.readValue(cartProductDeductions, DEDUCTIONS_TYPE));
        }
        void saveDraftRequest(QuoteRequest request) {
            draftRequest = JSON.writeValueAsString(request);
        }

        CheckoutDraft draft() {
            return new CheckoutDraft(view(), JSON.readValue(draftRequest, QuoteRequest.class));
        }
    }

    @Entity(name = "CheckoutOrder") @Table(name = "sales_orders") @DynamicUpdate
    public static class OrderEntity extends Snapshot {
        @Column(nullable = false, unique = true) String code;
        @Column(name = "quote_id", nullable = false, unique = true) UUID quoteId;
        String email;
        @Enumerated(EnumType.STRING) OrderStatus status;
        @Column(name = "payment_status") String paymentStatus = "UNPAID";
        @Column(name = "reservation_status") String reservationStatus = "HELD";
        @Version long version;
        @Column(name = "created_at", updatable = false) Instant createdAt;
        @Column(name = "delivered_at") Instant deliveredAt;
        @Column(name = "updated_at") Instant updatedAt;
        @ElementCollection
        @CollectionTable(name = "sales_order_items", joinColumns = @JoinColumn(name = "order_id"))
        @OrderBy("productId ASC") List<Item> items = new ArrayList<>();
        public OrderEntity() { }
        OrderEntity(UUID orderId, Quote quote, PaymentMethod payment, OrderStatus initialStatus,
                    String customerEmail, Instant expiry, Instant now) {
            id = orderId; copy(quote); code = "PC-" + orderId.toString().replace("-", "");
            quoteId = quote.id(); paymentMethod = payment; status = initialStatus; email = customerEmail;
            expiresAt = expiry; createdAt = now; updatedAt = now;
            if (initialStatus == OrderStatus.DELIVERED || initialStatus == OrderStatus.COMPLETED) {
                deliveredAt = now;
            }
            quote.items().forEach(line -> items.add(new Item(line)));
        }
        Order view(List<History> history) {
            return new Order(id, code, customerId, email, recipient, phone, address, provinceCode, districtCode,
                    wardCode, shippingMethod, paymentMethod, status, paymentStatus, reservationStatus, version,
                    expiresAt, createdAt, deliveredAt, subtotal, shippingFee, taxAmount, voucherCode, voucherRule(),
                    discountAmount, total, items.stream().map(Item::view).toList(), history);
        }
    }

    @Entity(name = "CheckoutVoucher") @Table(name = "sales_vouchers") @DynamicUpdate
    public static class VoucherEntity {
        @Id String code;
        String description;
        @Column(name = "discount_type") String discountType;
        @Column(name = "discount_value", precision = 19, scale = 2) BigDecimal discountValue;
        @Column(name = "min_order_subtotal", precision = 19, scale = 2) BigDecimal minOrderSubtotal;
        @Column(name = "max_discount_amount", precision = 19, scale = 2) BigDecimal maxDiscountAmount;
        @Column(name = "usage_limit") Integer usageLimit;
        @Column(name = "used_count") int usedCount;
        @Column(name = "per_user_limit") int perUserLimit;
        boolean active;
        @Column(name = "starts_at") Instant startsAt;
        @Column(name = "expires_at") Instant expiresAt;
        @Version long version;
        public VoucherEntity() { }
        OrderRepository.Voucher view() {
            return new OrderRepository.Voucher(code, description, discountType, discountValue, minOrderSubtotal,
                    maxDiscountAmount, usageLimit, usedCount, perUserLimit, active, startsAt, expiresAt, version);
        }
        VoucherView option() {
            return new VoucherView(code, description, discountType, discountValue, minOrderSubtotal, maxDiscountAmount, expiresAt);
        }
        VoucherRuleSnapshot rule() {
            return new VoucherRuleSnapshot(code, discountType, discountValue, minOrderSubtotal, maxDiscountAmount);
        }
    }

    @Entity(name = "CheckoutVoucherUsage") @Table(name = "sales_voucher_usages")
    public static class VoucherUsageEntity {
        @Id @Column(name = "order_id") UUID orderId;
        @Column(name = "voucher_code") String voucherCode;
        @Column(name = "customer_id") UUID customerId;
        @Column(name = "discount_amount", precision = 19, scale = 2) BigDecimal discountAmount;
        @Column(name = "created_at", updatable = false) Instant createdAt;
        public VoucherUsageEntity() { }
    }

    @Embeddable
    public static class IdempotencyId implements Serializable {
        @Column(name = "customer_id") UUID customerId;
        @Column(name = "key", length = 100) String key;
        public IdempotencyId() { }
        IdempotencyId(UUID customerId, String key) { this.customerId = customerId; this.key = key; }
        @Override public boolean equals(Object other) {
            return other instanceof IdempotencyId id && Objects.equals(customerId, id.customerId) && Objects.equals(key, id.key);
        }
        @Override public int hashCode() { return Objects.hash(customerId, key); }
    }

    @Entity(name = "CheckoutIdempotency") @Table(name = "sales_idempotency")
    public static class IdempotencyEntity {
        @EmbeddedId IdempotencyId id;
        @Column(name = "quote_id") UUID quoteId;
        @Enumerated(EnumType.STRING) @Column(name = "payment_method") PaymentMethod paymentMethod;
        @Column(name = "order_id") UUID orderId;
        public IdempotencyEntity() { }
    }

    @Entity(name = "CheckoutHistory") @Table(name = "sales_history")
    public static class HistoryEntity {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
        @Column(name = "order_id") UUID orderId;
        @Column(name = "from_status") String fromStatus;
        @Column(name = "to_status") String toStatus;
        @Column(name = "actor_id") UUID actorId;
        @Column(length = 500) String reason;
        @Column(name = "created_at", updatable = false) Instant createdAt;
        public HistoryEntity() { }
        History view() { return new History(fromStatus, toStatus, actorId, reason, createdAt); }
    }
}
