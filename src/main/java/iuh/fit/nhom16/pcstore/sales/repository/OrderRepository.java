package iuh.fit.nhom16.pcstore.sales.repository;

import iuh.fit.nhom16.pcstore.catalog.domain.CategoryWarrantyPolicy;
import iuh.fit.nhom16.pcstore.catalog.domain.Product;
import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.*;
import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.Settings;
import iuh.fit.nhom16.pcstore.sales.exception.OrderException;
import iuh.fit.nhom16.pcstore.sales.model.OrderStatus;
import iuh.fit.nhom16.pcstore.sales.repository.CheckoutEntities.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityExistsException;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Tuple;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** JPA persistence for the active sales_* checkout aggregate. */
@Repository("salesJpaOrderRepository")
@Transactional
public class OrderRepository {
    private static final int ORDER_PAGE_SIZE = 20;
    private static final Pattern SHORT_ORDER_CODE_PATTERN = Pattern.compile("^PC-([A-Z0-9]{4})-([A-Z0-9]{4})$");

    public static Optional<String[]> parseShortOrderCodeAffixes(String rawCode) {
        if (rawCode == null) return Optional.empty();
        Matcher matcher = SHORT_ORDER_CODE_PATTERN.matcher(rawCode.trim().toUpperCase(Locale.ROOT));
        if (!matcher.matches()) return Optional.empty();
        return Optional.of(new String[]{
                "PC-" + matcher.group(1) + "%",
                "%" + matcher.group(2)
        });
    }

    private final EntityManager em;
    private final Clock clock;

    public OrderRepository(EntityManager em, Clock clock) {
        this.em = em;
        this.clock = clock;
    }

    public record Stock(Line line, int available, String status, long version) {
        public Stock(Line line, int available, String status) {
            this(line, available, status, 0L);
        }
    }

    public record Voucher(
            String code,
            String description,
            String discountType,
            BigDecimal discountValue,
            BigDecimal minOrderSubtotal,
            BigDecimal maxDiscountAmount,
            Integer usageLimit,
            int usedCount,
            int perUserLimit,
            boolean active,
            Instant startsAt,
            Instant expiresAt,
            long version) {

        public VoucherRuleSnapshot toRuleSnapshot() {
            return new VoucherRuleSnapshot(code, discountType, discountValue, minOrderSubtotal, maxDiscountAmount);
        }
    }

    public Stock lockProduct(UUID id, int quantity) {
        Product product = em.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (product == null) {
            throw OrderException.conflict("PRODUCT_DELETED", "Sản phẩm không còn tồn tại hoặc đã bị xóa khỏi hệ thống.",
                    Map.of("productId", id));
        }
        return new Stock(new Line(id, product.getName(), product.getSku(), product.getPrice(), quantity,
                CategoryWarrantyPolicy.resolveWarrantyMonths(product.getWarrantyMonths(), product.getCategory())),
                product.getStockOnHand() - product.getReservedQuantity(), product.getStatus(),
                product.getVersion() == null ? 0 : product.getVersion());
    }

    public Map<UUID, Stock> readStock(Map<UUID, Integer> quantities) {
        return checkoutStock(quantities, false);
    }

    public Map<UUID, Stock> lockStock(Map<UUID, Integer> quantities) {
        return checkoutStock(quantities, true);
    }

    private Map<UUID, Stock> checkoutStock(Map<UUID, Integer> quantities, boolean lock) {
        if (quantities.isEmpty()) return Map.of();
        // Select scalar stock data to skip eager catalog associations.
        var query = em.createQuery("""
                select p.id as id, p.name as name, p.sku as sku, p.price as price,
                       p.warrantyMonths as warranty, c.slug as categorySlug,
                       p.stockOnHand - p.reservedQuantity as available,
                       p.status as status, p.version as version
                from Product p left join p.category c where p.id in :ids order by p.id
                """, Tuple.class).setParameter("ids", quantities.keySet());
        if (lock) query.setLockMode(LockModeType.PESSIMISTIC_WRITE);
        Map<UUID, Stock> stocks = new HashMap<>();
        for (Tuple row : query.getResultList()) {
            UUID id = row.get("id", UUID.class);
            Short warranty = row.get("warranty", Short.class);
            String categorySlug = row.get("categorySlug", String.class);
            Line line = new Line(id, row.get("name", String.class), row.get("sku", String.class),
                    row.get("price", BigDecimal.class), quantities.get(id),
                    CategoryWarrantyPolicy.resolveWarrantyMonths(warranty, categorySlug));
            Long version = row.get("version", Long.class);
            stocks.put(id, new Stock(line, row.get("available", Integer.class), row.get("status", String.class),
                    version == null ? 0 : version));
        }
        return stocks;
    }

    public Optional<Voucher> findVoucher(String code) {
        return voucher(code, false).map(VoucherEntity::view);
    }

    public Optional<Voucher> lockVoucher(String code) {
        return voucher(code, true).map(VoucherEntity::view);
    }

    private Optional<VoucherEntity> voucher(String code, boolean lock) {
        if (code == null || code.isBlank()) return Optional.empty();
        return Optional.ofNullable(em.find(VoucherEntity.class, code.trim().toUpperCase(Locale.ROOT),
                lock ? LockModeType.PESSIMISTIC_WRITE : LockModeType.NONE));
    }

    public int countCustomerVoucherUsage(String code, UUID customerId) {
        return em.createQuery("""
                select count(u) from CheckoutVoucherUsage u
                where u.voucherCode = :code and u.customerId = :customer
                """, Long.class).setParameter("code", code).setParameter("customer", customerId)
                .getSingleResult().intValue();
    }

    public List<VoucherView> activeVouchers(UUID customerId, Instant now) {
        return availableVoucherEntities(customerId, now).stream().map(VoucherEntity::option).toList();
    }

    public List<VoucherRuleSnapshot> availableVoucherRules(UUID customerId, Instant now) {
        return availableVoucherEntities(customerId, now).stream().map(VoucherEntity::rule).toList();
    }

    private List<VoucherEntity> availableVoucherEntities(UUID customerId, Instant now) {
        return em.createQuery("""
                select v from CheckoutVoucher v where v.active = true
                and v.startsAt <= :now and v.expiresAt > :now
                and (v.usageLimit is null or v.usedCount < v.usageLimit)
                and (select count(u) from CheckoutVoucherUsage u
                     where u.voucherCode = v.code and u.customerId = :customerId) < v.perUserLimit
                order by v.minOrderSubtotal, v.code
                """, VoucherEntity.class).setParameter("now", now).setParameter("customerId", customerId)
                .getResultList();
    }

    public List<Voucher> percentVouchers(String query, int offset, int limit) {
        return em.createQuery("""
                select v from CheckoutVoucher v where v.discountType = 'PERCENT'
                and (:query = '' or locate(:query, lower(v.code)) > 0 or locate(:query, lower(v.description)) > 0)
                order by v.code
                """, VoucherEntity.class).setParameter("query", query)
                .setFirstResult(offset).setMaxResults(limit).getResultList().stream()
                .map(VoucherEntity::view).toList();
    }

    public Voucher createPercentVoucher(String code, Settings settings) {
        VoucherEntity entity = new VoucherEntity();
        entity.code = code;
        entity.discountType = "PERCENT";
        applyVoucherSettings(entity, settings);
        try {
            em.persist(entity);
            em.flush();
        } catch (EntityExistsException ex) {
            throw duplicateVoucher();
        } catch (ConstraintViolationException ex) {
            if ("23505".equals(ex.getSQLState())) {
                throw duplicateVoucher();
            }
            throw ex;
        }
        return entity.view();
    }

    public Voucher updatePercentVoucher(String code, long expectedVersion, Settings settings) {
        VoucherEntity entity = voucher(code, true).filter(v -> "PERCENT".equals(v.discountType))
                .orElseThrow(() -> new OrderException(HttpStatus.NOT_FOUND, "VOUCHER_NOT_FOUND", "Không tìm thấy mã giảm giá phần trăm."));
        if (entity.version != expectedVersion) {
            throw OrderException.conflict("VOUCHER_VERSION_CONFLICT",
                    "Mã hoặc số lượt sử dụng đã thay đổi. Hãy tải lại danh sách và mở lại mã để chỉnh sửa.");
        }
        if (settings.usageLimit() != null && settings.usageLimit() < entity.usedCount) {
            throw OrderException.conflict("VOUCHER_LIMIT_BELOW_USAGE",
                    "Tổng lượt cho phép phải từ " + entity.usedCount + " trở lên vì mã đã được sử dụng.");
        }
        applyVoucherSettings(entity, settings);
        em.flush();
        return entity.view();
    }

    private static OrderException duplicateVoucher() {
        return OrderException.conflict("VOUCHER_CODE_EXISTS", "Mã giảm giá đã tồn tại.");
    }

    private static void applyVoucherSettings(VoucherEntity entity, Settings settings) {
        entity.description = settings.description().trim();
        entity.discountValue = settings.discountValue();
        entity.minOrderSubtotal = settings.minOrderSubtotal();
        entity.maxDiscountAmount = settings.maxDiscountAmount();
        entity.usageLimit = settings.usageLimit();
        entity.perUserLimit = settings.perUserLimit();
        entity.active = settings.active();
        entity.startsAt = settings.startsAt();
        entity.expiresAt = settings.expiresAt();
    }

    public void consumeVoucher(String code, long expectedVersion, UUID orderId, UUID customerId, BigDecimal discountAmount) {
        VoucherEntity voucher = voucher(code, true).orElseThrow(() ->
                OrderException.conflict("VOUCHER_EXHAUSTED", "Mã giảm giá không còn tồn tại."));
        if (!voucher.active || voucher.version != expectedVersion
                || (voucher.usageLimit != null && voucher.usedCount >= voucher.usageLimit)) {
            throw OrderException.conflict("VOUCHER_EXHAUSTED", "Mã giảm giá vừa hết lượt sử dụng hoặc đã thay đổi.");
        }
        voucher.usedCount++;
        VoucherUsageEntity usage = new VoucherUsageEntity();
        usage.orderId = orderId; usage.voucherCode = code; usage.customerId = customerId;
        usage.discountAmount = discountAmount; usage.createdAt = clock.instant();
        em.persist(usage);
        em.flush();
    }

    public void updateVoucherUsageDiscount(UUID orderId, BigDecimal discountAmount) {
        VoucherUsageEntity usage = em.find(VoucherUsageEntity.class, orderId, LockModeType.PESSIMISTIC_WRITE);
        if (usage != null) usage.discountAmount = discountAmount;
    }

    public void releaseVoucher(UUID orderId) {
        VoucherUsageEntity usage = em.find(VoucherUsageEntity.class, orderId, LockModeType.PESSIMISTIC_WRITE);
        if (usage == null) return;
        VoucherEntity voucher = voucher(usage.voucherCode, true).orElseThrow(OrderException::missing);
        voucher.usedCount = Math.max(0, voucher.usedCount - 1);
        em.remove(usage);
        em.flush();
    }

    public void saveQuote(Quote quote) {
        em.persist(new QuoteEntity(quote));
    }

    public void saveQuote(Quote quote, QuoteRequest request) {
        QuoteEntity entity = new QuoteEntity(quote);
        entity.saveDraftRequest(request);
        em.persist(entity);
    }

    public Quote lockQuote(UUID id, UUID customer) {
        return unusedQuote(id, customer, LockModeType.PESSIMISTIC_WRITE).view();
    }

    public CheckoutDraft checkoutDraft(UUID id, UUID customer, Instant now) {
        QuoteEntity quote = unusedQuote(id, customer, LockModeType.NONE);
        if (quote.draftRequest == null) throw OrderException.missing();
        if (!quote.expiresAt.isAfter(now)) throw OrderException.quoteExpired();
        return quote.draft();
    }

    public CheckoutDraftPage listCheckoutDrafts(UUID customer, int page, Instant now) {
        var rows = em.createQuery("""
                select q.id, q.recipient, q.expiresAt, q.total, case when q.expiresAt <= :now then true else false end
                from CheckoutQuote q where q.customerId = :customer and q.draftRequest is not null
                      and q.consumed = false and q.superseded = false
                order by q.expiresAt desc, q.id
                """, CheckoutDraftSummary.class).setParameter("customer", customer).setParameter("now", now)
                .setFirstResult(Math.multiplyExact(page, ORDER_PAGE_SIZE)).setMaxResults(ORDER_PAGE_SIZE + 1).getResultList();
        boolean hasNext = rows.size() > ORDER_PAGE_SIZE;
        return new CheckoutDraftPage(hasNext ? rows.subList(0, ORDER_PAGE_SIZE) : rows, hasNext);
    }

    public void supersedeDraft(UUID id, UUID customer, Instant now) {
        QuoteEntity previous = unusedQuote(id, customer, LockModeType.PESSIMISTIC_WRITE);
        if (previous.expiresAt.isAfter(now)) previous.superseded = true;
    }

    private QuoteEntity unusedQuote(UUID id, UUID customer, LockModeType lock) {
        QuoteEntity quote = em.find(QuoteEntity.class, id, lock);
        if (quote == null || !customer.equals(quote.customerId)) throw OrderException.missing();
        if (quote.consumed || quote.superseded) {
            throw OrderException.conflict("QUOTE_USED", "Đơn đã lưu đã được xác nhận hoặc thay thế. Vui lòng xem lại đơn hàng của bạn.");
        }
        return quote;
    }

    public List<Line> orderLines(UUID id) {
        return order(id, false).items.stream().map(Item::view).toList();
    }

    public Optional<UUID> replay(UUID customer, String key, PlaceRequest request) {
        return receipt(customer, key).map(receipt -> {
            if (!request.quoteId().equals(receipt.quoteId) || request.paymentMethod() != receipt.paymentMethod) {
                throw OrderException.conflict("IDEMPOTENCY_CONFLICT", "Khóa định danh thao tác đã được dùng cho yêu cầu đặt hàng khác.");
            }
            return receipt.orderId;
        });
    }

    private Optional<IdempotencyEntity> receipt(UUID customer, String key) {
        return Optional.ofNullable(em.find(IdempotencyEntity.class, new IdempotencyId(customer, key)));
    }

    public Optional<UUID> findOrderByIdempotencyKey(UUID customer, String key) {
        return receipt(customer, key).map(receipt -> receipt.orderId);
    }

    public void create(UUID id, Quote quote, PaymentMethod paymentMethod, OrderStatus initialStatus, String email, Instant expiry) {
        if (quote.items() == null || quote.items().isEmpty()) {
            throw OrderException.conflict("EMPTY_ORDER_ITEMS", "Đơn hàng phải có ít nhất một sản phẩm chi tiết.");
        }
        QuoteEntity source = unusedQuote(quote.id(), quote.customerId(), LockModeType.PESSIMISTIC_WRITE);
        source.consumed = true;
        em.persist(new OrderEntity(id, quote, paymentMethod, initialStatus, email, expiry, clock.instant()));
        // Persist the aggregate and its items before usages/history with scalar order_id FKs.
        // Flush is not commit: any later failure still rolls back the complete placement.
        em.flush();
    }

    public void remember(UUID customer, String key, PlaceRequest request, UUID order) {
        IdempotencyEntity receipt = new IdempotencyEntity();
        receipt.id = new IdempotencyId(customer, key); receipt.quoteId = request.quoteId();
        receipt.paymentMethod = request.paymentMethod(); receipt.orderId = order;
        em.persist(receipt);
    }

    private OrderEntity order(UUID id, boolean lock) {
        OrderEntity order = em.find(OrderEntity.class, id, lock ? LockModeType.PESSIMISTIC_WRITE : LockModeType.NONE);
        if (order == null) throw OrderException.missing();
        return order;
    }

    public Order get(UUID id, boolean lock) {
        return order(id, lock).view(history(id));
    }

    public List<Order> deliveredOrCompletedOrders(UUID customer) {
        List<UUID> ids = em.createQuery("""
                select o.id from CheckoutOrder o
                where o.customerId = :customer and o.status in :statuses
                order by o.createdAt desc, o.id
                """, UUID.class)
                .setParameter("customer", customer)
                .setParameter("statuses", List.of(OrderStatus.DELIVERED, OrderStatus.COMPLETED))
                .setMaxResults(100)
                .getResultList();
        return ids.stream().map(id -> get(id, false)).toList();
    }

    public Optional<Order> findByCodeForCustomer(UUID customer, String code) {
        if (code == null || code.isBlank()) return Optional.empty();
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        List<UUID> ids = em.createQuery("""
                select o.id from CheckoutOrder o
                where o.customerId = :customer and upper(o.code) = :code
                """, UUID.class)
                .setParameter("customer", customer)
                .setParameter("code", normalized)
                .setMaxResults(1)
                .getResultList();
        if (ids.isEmpty()) {
            Optional<String[]> affixes = parseShortOrderCodeAffixes(normalized);
            if (affixes.isPresent()) {
                ids = em.createQuery("""
                        select o.id from CheckoutOrder o
                        where o.customerId = :customer
                          and upper(o.code) like :prefix
                          and upper(o.code) like :suffix
                        order by o.createdAt desc, o.id
                        """, UUID.class)
                        .setParameter("customer", customer)
                        .setParameter("prefix", affixes.get()[0])
                        .setParameter("suffix", affixes.get()[1])
                        .setMaxResults(1)
                        .getResultList();
            }
        }
        return ids.isEmpty() ? Optional.empty() : Optional.of(get(ids.getFirst(), false));
    }

    public List<UUID> list(UUID customer, int page) {
        var query = em.createQuery("select o.id from CheckoutOrder o "
                + (customer == null ? "" : "where o.customerId = :customer ")
                + "order by o.createdAt desc, o.id", UUID.class);
        if (customer != null) query.setParameter("customer", customer);
        return query.setFirstResult(Math.multiplyExact(page, ORDER_PAGE_SIZE)).setMaxResults(ORDER_PAGE_SIZE).getResultList();
    }

    public OrderSummaryPage listCustomerSummaries(UUID customer, int page) {
        List<OrderSummary> rows = em.createQuery("""
                select o.id, o.code, o.recipient, o.phone, o.address, o.shippingMethod, o.paymentMethod,
                       o.status, o.paymentStatus, o.version, o.expiresAt, o.createdAt, o.total
                from CheckoutOrder o
                where o.customerId = :customer
                order by o.createdAt desc, o.id
                """, OrderSummary.class).setParameter("customer", customer)
                .setFirstResult(Math.multiplyExact(page, ORDER_PAGE_SIZE)).setMaxResults(ORDER_PAGE_SIZE + 1).getResultList();
        boolean hasNext = rows.size() > ORDER_PAGE_SIZE;
        return new OrderSummaryPage(hasNext ? rows.subList(0, ORDER_PAGE_SIZE) : rows, hasNext);
    }

    public List<UUID> expired(Instant now) {
        return em.createQuery("""
                select o.id from CheckoutOrder o where o.status in :statuses
                and o.paymentStatus in ('UNPAID', 'FAILED') and o.expiresAt <= :now order by o.expiresAt
                """, UUID.class).setParameter("statuses", List.of(OrderStatus.PENDING_PAYMENT, OrderStatus.PENDING_CONFIRMATION))
                .setParameter("now", now).setMaxResults(100).getResultList();
    }

    public void reserve(UUID id, int delta) {
        Product product = em.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (product == null) throw OrderException.conflict("INSUFFICIENT_STOCK", "Sản phẩm không còn tồn tại.");
        long reserved = (long) product.getReservedQuantity() + delta;
        if (reserved < 0 || reserved > product.getStockOnHand()
                || (delta > 0 && (!"ACTIVE".equals(product.getStatus()) || product.getStockOnHand() <= 0))) {
            throw OrderException.conflict("INSUFFICIENT_STOCK", "Không đủ tồn kho khả dụng hoặc sản phẩm không còn tồn tại.");
        }
        product.setReservedQuantity((int) reserved);
        product.setUpdatedAt(OffsetDateTime.now(clock));
        em.flush();
    }

    public void reserveStock(Map<UUID, Integer> quantities) {
        if (quantities.isEmpty()) return;
        var ids = new ArrayList<>(quantities.keySet());
        var increments = new StringBuilder("case p.id");
        for (int index = 0; index < ids.size(); index++) {
            increments.append(" when :id").append(index).append(" then :quantity").append(index);
        }
        increments.append(" else 0 end");
        // Checkout has locked these rows without loading Product entities into the persistence context.
        var update = em.createQuery("""
                update versioned Product p
                set p.reservedQuantity = p.reservedQuantity + (%1$s), p.updatedAt = :now
                where p.id in :ids and p.status = 'ACTIVE'
                and (%1$s) <= p.stockOnHand - p.reservedQuantity
                """.formatted(increments)).setParameter("now", OffsetDateTime.now(clock)).setParameter("ids", ids);
        for (int index = 0; index < ids.size(); index++) {
            UUID id = ids.get(index);
            int quantity = quantities.get(id);
            if (quantity <= 0) throw new IllegalArgumentException("Reserved quantity must be positive");
            update.setParameter("id" + index, id).setParameter("quantity" + index, quantity);
        }
        if (update.executeUpdate() != ids.size()) {
            throw OrderException.conflict("INSUFFICIENT_STOCK", "Không đủ tồn kho khả dụng hoặc sản phẩm không còn tồn tại.");
        }
    }

    public void consume(UUID id, int quantity) {
        Product product = em.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (product == null || product.getReservedQuantity() < quantity || product.getStockOnHand() < quantity) {
            throw OrderException.conflict("INVENTORY_CONFLICT", "Tồn kho cần được kiểm tra lại.");
        }
        product.setStockOnHand(product.getStockOnHand() - quantity);
        product.setReservedQuantity(product.getReservedQuantity() - quantity);
        product.setUpdatedAt(OffsetDateTime.now(clock));
        em.flush();
    }

    public void state(Order order, OrderStatus status, String reservation) {
        OrderEntity entity = order(order.id(), true);
        Instant now = clock.instant();
        entity.status = status;
        entity.reservationStatus = reservation;
        if (status == OrderStatus.DELIVERED || (status == OrderStatus.COMPLETED && entity.deliveredAt == null)) {
            entity.deliveredAt = now;
        }
        entity.updatedAt = now;
        em.flush();
    }

    public void history(UUID id, String from, String to, UUID actor, String reason) {
        HistoryEntity history = new HistoryEntity();
        history.orderId = id; history.fromStatus = from; history.toStatus = to; history.actorId = actor;
        history.reason = reason; history.createdAt = clock.instant();
        em.persist(history);
    }

    private List<History> history(UUID id) {
        return em.createQuery("select h from CheckoutHistory h where h.orderId = :id order by h.id", HistoryEntity.class)
                .setParameter("id", id).getResultList().stream().map(HistoryEntity::view).toList();
    }

    public void updateItemQuantityAndPricing(Order order, UUID product, int quantity,
                                             PricingBreakdown pricing, VoucherRuleSnapshot rule) {
        OrderEntity entity = order(order.id(), true);
        Item item = entity.items.stream().filter(line -> line.productId.equals(product)).findFirst()
                .orElseThrow(OrderException::missing);
        item.quantity = quantity;
        item.lineTotal = item.unitPrice.multiply(BigDecimal.valueOf(quantity));
        entity.subtotal = pricing.subtotal(); entity.setVoucher(pricing.voucherCode(), rule);
        entity.discountAmount = pricing.discountAmount(); entity.total = pricing.total();
        entity.updatedAt = clock.instant();
        em.flush();
    }

    public void paymentStatus(Order order, String status) {
        OrderEntity entity = order(order.id(), true);
        entity.paymentStatus = status; entity.updatedAt = clock.instant();
        em.flush();
    }
}
