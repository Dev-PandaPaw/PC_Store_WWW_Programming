package iuh.fit.nhom16.pcstore.sales.repository;

import iuh.fit.nhom16.pcstore.cart.entity.*;
import iuh.fit.nhom16.pcstore.cart.repository.*;
import iuh.fit.nhom16.pcstore.catalog.domain.Category;
import iuh.fit.nhom16.pcstore.catalog.domain.Product;
import iuh.fit.nhom16.pcstore.catalog.domain.ProductSpec;
import iuh.fit.nhom16.pcstore.identity.domain.User;
import iuh.fit.nhom16.pcstore.identity.infrastructure.UserRepository;
import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.*;
import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.CreateRequest;
import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.Settings;
import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.UpdateRequest;
import iuh.fit.nhom16.pcstore.sales.exception.OrderException;
import iuh.fit.nhom16.pcstore.sales.model.OrderStatus;
import iuh.fit.nhom16.pcstore.sales.repository.CheckoutEntities.*;
import iuh.fit.nhom16.pcstore.sales.security.OrderActorResolver;
import iuh.fit.nhom16.pcstore.sales.service.OrderService;
import iuh.fit.nhom16.pcstore.sales.service.VoucherAdminService;
import iuh.fit.nhom16.pcstore.cart.security.CartOwnerResolver;
import jakarta.persistence.Entity;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real ORM/SQL/transactions, isolated in-memory DB; PostgreSQL lock tests remain in OrderPostgresTest. */
class OrderJpaPersistenceTest {
    static SessionFactory factory;
    static final Instant NOW = Instant.parse("2026-11-30T07:00:00Z");
    static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @BeforeAll
    static void database() {
        Configuration configuration = new Configuration()
                .addAnnotatedClass(Product.class).addAnnotatedClass(Category.class).addAnnotatedClass(ProductSpec.class)
                .addAnnotatedClass(User.class)
                .addAnnotatedClass(CartEntity.class).addAnnotatedClass(CartItemEntity.class)
                .addAnnotatedClass(CartAddOperationEntity.class).addAnnotatedClass(CartMergeReceiptEntity.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:checkout_" + UUID.randomUUID()
                        + ";MODE=PostgreSQL;NON_KEYWORDS=KEY;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.show_sql", "false");
        for (Class<?> type : CheckoutEntities.class.getDeclaredClasses()) {
            if (type.isAnnotationPresent(Entity.class)) configuration.addAnnotatedClass(type);
        }
        factory = configuration.buildSessionFactory();
    }

    @AfterAll static void close() { if (factory != null) factory.close(); }

    static <T> T tx(Function<Session, T> work) {
        return tx(factory.openSession(), work);
    }

    private static <T> T tx(Session session, Function<Session, T> work) {
        try (session) {
            var transaction = session.beginTransaction();
            try {
                T result = work.apply(session);
                transaction.commit();
                return result;
            } catch (RuntimeException | Error failure) {
                if (transaction.isActive()) transaction.rollback();
                throw failure;
            }
        }
    }

    OrderRepository repository(Session session) { return new OrderRepository(session, CLOCK); }

    @Test
    void customerSummariesUseOnePageQueryAndOneAccessCheck() {
        UUID product = product(100);
        UUID customer = voucherActor("CUSTOMER");
        UUID otherCustomer = voucherActor("CUSTOMER");
        UUID adminOnly = voucherActor("ADMIN");
        List<UUID> ids = new java.util.ArrayList<>();
        tx(session -> {
            for (int index = 0; index <= 21; index++) {
                Clock orderClock = Clock.fixed(NOW.plusSeconds(index), ZoneOffset.UTC);
                OrderRepository repo = new OrderRepository(session, orderClock);
                Quote quote = quote(product, index == 21 ? otherCustomer : customer, null, null, BigDecimal.ZERO);
                UUID id = UUID.randomUUID();
                repo.saveQuote(quote);
                repo.reserve(product, 2);
                repo.create(id, quote, PaymentMethod.COD, OrderStatus.PENDING_CONFIRMATION,
                        "customer@example.test", NOW.plusSeconds(3600));
                if (index < 21) ids.add(id);
            }
            return null;
        });

        var statistics = factory.getStatistics();
        boolean enabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            long initialQueries = statistics.getPrepareStatementCount();
            OrderSummaryPage first = tx(session -> service(session).listCustomerSummaries(customer, 0));
            assertEquals(2, statistics.getPrepareStatementCount() - initialQueries);
            assertTrue(first.hasNext());
            assertEquals(ids.reversed().subList(0, 20), first.items().stream().map(OrderSummary::id).toList());
            assertEquals(OrderStatus.PENDING_CONFIRMATION, first.items().getFirst().status());
            assertEquals(0, new BigDecimal("2050000").compareTo(first.items().getFirst().total()));

            OrderSummaryPage second = tx(session -> repository(session).listCustomerSummaries(customer, 1));
            assertEquals(List.of(ids.getFirst()), second.items().stream().map(OrderSummary::id).toList());
            assertFalse(second.hasNext());
        } finally {
            statistics.setStatisticsEnabled(enabled);
        }
        assertEquals("ROLE_REQUIRED", assertThrows(OrderException.class, () ->
                tx(session -> service(session).listCustomerSummaries(adminOnly, 0))).code());
    }

    UUID product(int stock) {
        return tx(session -> {
            Category category = new Category(); category.setName("Components"); category.setSlug(UUID.randomUUID().toString());
            session.persist(category);
            Product product = new Product(); product.setCategory(category); product.setName("RAM");
            product.setSlug(UUID.randomUUID().toString()); product.setSku(UUID.randomUUID().toString());
            product.setPrice(new BigDecimal("1000000.00")); product.setStockOnHand(stock);
            session.persist(product);
            return product.getId();
        });
    }

    Quote quote(UUID product, UUID customer, String voucher, VoucherRuleSnapshot rule, BigDecimal discount) {
        Line line = new Line(product, "RAM", "RAM-SNAPSHOT", new BigDecimal("1000000.00"), 2, 36);
        return new Quote(UUID.randomUUID(), customer, 3, "Customer", "+84912345678", "Address",
                79, 760, 26740, ShippingMethod.EXPRESS, PaymentMethod.COD, NOW.plusSeconds(600), List.of(line),
                line.subtotal(), new BigDecimal("50000"), BigDecimal.ZERO, voucher, rule, discount,
                line.subtotal().add(new BigDecimal("50000")).subtract(discount));
    }

    Quote quote(UUID product) { return quote(product, UUID.randomUUID(), null, null, BigDecimal.ZERO); }

    UUID create(Quote quote) {
        UUID id = UUID.randomUUID();
        tx(session -> {
            OrderRepository repo = repository(session);
            repo.saveQuote(quote); repo.reserve(quote.items().getFirst().productId(), 2);
            repo.create(id, quote, PaymentMethod.COD, OrderStatus.PENDING_CONFIRMATION, "customer@example.test", NOW.plusSeconds(3600));
            return null;
        });
        return id;
    }

    @Test
    void quoteOrderItemsHistoryAndIdempotencyRoundTripThroughJpa() {
        UUID product = product(10); Quote quote = quote(product); UUID id = UUID.randomUUID();
        PlaceRequest request = new PlaceRequest(quote.id(), PaymentMethod.COD);
        tx(session -> {
            OrderRepository repo = repository(session);
            repo.saveQuote(quote); session.flush(); session.clear();
            Quote persisted = repo.lockQuote(quote.id(), quote.customerId());
            assertEquals(quote.items(), persisted.items());
            assertEquals(0, quote.total().compareTo(persisted.total()));
            assertThrows(OrderException.class, () -> repo.lockQuote(quote.id(), UUID.randomUUID()));
            repo.reserve(product, 2);
            repo.create(id, quote, PaymentMethod.COD, OrderStatus.PENDING_CONFIRMATION, "customer@example.test", NOW.minusSeconds(1));
            repo.history(id, null, "PENDING_CONFIRMATION", quote.customerId(), "Created");
            repo.remember(quote.customerId(), "request-123", request, id);
            return null;
        });
        tx(session -> {
            OrderRepository repo = repository(session);
            Order result = repo.get(id, false);
            assertEquals(quote.items(), result.items()); assertEquals(1, result.history().size());
            assertEquals(id, repo.replay(quote.customerId(), "request-123", request).orElseThrow());
            assertEquals(id, repo.findOrderByIdempotencyKey(quote.customerId(), "request-123").orElseThrow());
            assertThrows(OrderException.class, () -> repo.replay(quote.customerId(), "request-123",
                    new PlaceRequest(quote.id(), PaymentMethod.VNPAY)));
            assertThrows(OrderException.class, () -> repo.lockQuote(quote.id(), quote.customerId()));
            assertEquals(List.of(id), repo.list(quote.customerId(), 0));
            assertTrue(repo.expired(NOW).contains(id));
            return null;
        });
    }

    @Test
    void quantityPricingAndLifecycleFlushVersionsAndInventory() {
        UUID product = product(10); Quote quote = quote(product); UUID id = create(quote);
        tx(session -> {
            OrderRepository repo = repository(session); Order original = repo.get(id, true);
            repo.reserve(product, 1);
            PricingBreakdown pricing = PricingBreakdown.of(new BigDecimal("3000000"), new BigDecimal("50000"),
                    BigDecimal.ZERO, null, BigDecimal.ZERO);
            repo.updateItemQuantityAndPricing(original, product, 3, pricing, null);
            Order edited = repo.get(id, false);
            assertTrue(edited.version() > original.version());
            assertEquals(3, edited.items().getFirst().quantity());
            assertEquals(0, new BigDecimal("3050000").compareTo(edited.total()));
            repo.consume(product, 3); repo.state(edited, OrderStatus.SHIPPING, "CONSUMED");
            Order shipped = repo.get(id, false); repo.paymentStatus(shipped, "PAID");
            Order paid = repo.get(id, false); assertTrue(paid.version() > shipped.version());
            session.clear();
            Product persisted = session.find(Product.class, product);
            assertEquals(7, persisted.getStockOnHand()); assertEquals(0, persisted.getReservedQuantity());
            assertEquals("PAID", repo.get(id, false).paymentStatus());
            return null;
        });
    }

    @Test
    void voucherUsageLimitsDiscountUpdatesAndReleasePersistTogether() {
        UUID product = product(10); String code = ("V" + UUID.randomUUID().toString().replace("-", "")).toUpperCase(java.util.Locale.ROOT);
        VoucherRuleSnapshot rule = new VoucherRuleSnapshot(code, "FIXED", new BigDecimal("50000"), BigDecimal.ZERO, null);
        Quote quote = quote(product, UUID.randomUUID(), code, rule, new BigDecimal("50000"));
        UUID id = create(quote);
        tx(session -> {
            VoucherEntity voucher = new VoucherEntity(); voucher.code = code; voucher.description = "Test voucher";
            voucher.discountType = "FIXED"; voucher.discountValue = new BigDecimal("50000");
            voucher.minOrderSubtotal = BigDecimal.ZERO; voucher.usageLimit = 1; voucher.perUserLimit = 1;
            voucher.active = true; voucher.startsAt = NOW.minusSeconds(1); voucher.expiresAt = NOW.plusSeconds(600);
            session.persist(voucher);
            return null;
        });
        tx(session -> {
            OrderRepository repo = repository(session); var voucher = repo.lockVoucher(code).orElseThrow();
            assertTrue(repo.activeVouchers(quote.customerId(), NOW).stream().anyMatch(option -> option.code().equals(code)));
            repo.consumeVoucher(code, voucher.version(), id, quote.customerId(), new BigDecimal("50000"));
            assertEquals(1, repo.countCustomerVoucherUsage(code, quote.customerId()));
            assertTrue(repo.activeVouchers(UUID.randomUUID(), NOW).stream().noneMatch(option -> option.code().equals(code)));
            assertThrows(OrderException.class, () -> repo.consumeVoucher(code, voucher.version(), UUID.randomUUID(),
                    quote.customerId(), BigDecimal.ONE));
            repo.updateVoucherUsageDiscount(id, new BigDecimal("40000")); session.flush(); session.clear();
            assertEquals(0, new BigDecimal("40000").compareTo(session.find(VoucherUsageEntity.class, id).discountAmount));
            repo.releaseVoucher(id);
            assertEquals(0, repo.countCustomerVoucherUsage(code, quote.customerId()));
            assertEquals(0, repo.findVoucher(code).orElseThrow().usedCount());
            VoucherRuleSnapshot savedRule = repo.get(id, false).voucherRule();
            assertEquals(rule.code(), savedRule.code());
            assertEquals(0, rule.calculateDiscount(quote.subtotal()).compareTo(savedRule.calculateDiscount(quote.subtotal())));
            return null;
        });
    }

    @Test
    void adminCreatesSearchesAndDisablesPercentVoucherWithoutChangingOrderSnapshot() {
        UUID admin = voucherActor("ADMIN");
        UUID customer = voucherActor("CUSTOMER");
        UUID product = product(10);
        Settings settings = new Settings("Giảm cho bộ PC", BigDecimal.TEN, new BigDecimal("1500000"),
                new BigDecimal("100000"), 2, 1, true, NOW.minusSeconds(1), NOW.plusSeconds(600));
        var request = new CreateRequest("  test-pc_10 ", settings);
        OrderException forbidden = assertThrows(OrderException.class, () -> tx(session ->
                voucherAdmin(session).create(customer, request)));
        assertEquals("ROLE_REQUIRED", forbidden.code());
        var voucher = tx(session -> voucherAdmin(session).create(admin, request));
        assertEquals("TEST-PC_10", voucher.code());
        assertEquals("PERCENT", voucher.discountType());
        assertEquals(BigDecimal.ZERO, voucher.toRuleSnapshot().calculateDiscount(new BigDecimal("1499999")));
        assertEquals(new BigDecimal("100000"), voucher.toRuleSnapshot().calculateDiscount(new BigDecimal("2000000")));

        String code = voucher.code();
        OrderException duplicate = assertThrows(OrderException.class, () -> tx(session ->
                voucherAdmin(session).create(admin, new CreateRequest(code, settings))));
        assertEquals("VOUCHER_CODE_EXISTS", duplicate.code());
        tx(session -> {
            OrderRepository repo = repository(session);
            var matches = voucherAdmin(session).list(admin, "TEST-PC_10", 0);
            assertEquals(List.of(code), matches.items().stream().map(OrderRepository.Voucher::code).toList());
            assertFalse(matches.hasNext());
            assertTrue(repo.activeVouchers(customer, NOW).stream().anyMatch(v -> code.equals(v.code())));
            assertTrue(repo.availableVoucherRules(customer, NOW.minusSeconds(2)).stream().noneMatch(v -> code.equals(v.code())));
            assertTrue(repo.availableVoucherRules(customer, settings.expiresAt()).stream().noneMatch(v -> code.equals(v.code())));
            return null;
        });

        Quote firstQuote = quote(product, UUID.randomUUID(), code, voucher.toRuleSnapshot(), new BigDecimal("100000"));
        Quote secondQuote = quote(product, UUID.randomUUID(), code, voucher.toRuleSnapshot(), new BigDecimal("100000"));
        UUID firstId = create(firstQuote);
        UUID secondId = create(secondQuote);
        var afterUsage = tx(session -> {
            OrderRepository repo = repository(session);
            repo.consumeVoucher(code, voucher.version(), firstId, firstQuote.customerId(), firstQuote.discountAmount());
            assertTrue(repo.availableVoucherRules(firstQuote.customerId(), NOW).stream().noneMatch(v -> code.equals(v.code())));
            assertTrue(repo.availableVoucherRules(secondQuote.customerId(), NOW).stream().anyMatch(v -> code.equals(v.code())));
            repo.consumeVoucher(code, repo.lockVoucher(code).orElseThrow().version(), secondId,
                    secondQuote.customerId(), secondQuote.discountAmount());
            return repo.findVoucher(code).orElseThrow();
        });

        Settings edited = new Settings("Đã tắt", new BigDecimal("5"), BigDecimal.ZERO,
                null, 2, 1, false, settings.startsAt(), settings.expiresAt());
        Settings belowUsage = new Settings("Giảm lượt", BigDecimal.TEN, BigDecimal.ZERO,
                null, 1, 1, true, settings.startsAt(), settings.expiresAt());
        OrderException stale = assertThrows(OrderException.class, () -> tx(session ->
                voucherAdmin(session).update(admin, code, new UpdateRequest(voucher.version(), edited))));
        assertEquals("VOUCHER_VERSION_CONFLICT", stale.code());
        OrderException tooFew = assertThrows(OrderException.class, () -> tx(session ->
                voucherAdmin(session).update(admin, code, new UpdateRequest(afterUsage.version(), belowUsage))));
        assertEquals("VOUCHER_LIMIT_BELOW_USAGE", tooFew.code());

        tx(session -> {
            OrderRepository repo = repository(session);
            var updated = voucherAdmin(session)
                    .update(admin, code, new UpdateRequest(afterUsage.version(), edited));
            assertFalse(updated.active());
            assertEquals(2, updated.usedCount());
            repo.releaseVoucher(secondId);
            assertTrue(repo.activeVouchers(customer, NOW).stream().noneMatch(v -> code.equals(v.code())));
            Order first = repo.get(firstId, false);
            assertEquals(0, first.discountAmount().compareTo(new BigDecimal("100000")));
            assertEquals(0, first.voucherRule().discountValue().compareTo(BigDecimal.TEN));
            return null;
        });
    }

    private UUID voucherActor(String role) {
        return tx(session -> {
            User user = new User(UUID.randomUUID() + "@example.test", "hash", role, "+84912345678");
            user.setRoles(Set.of("ROLE_" + role));
            session.persist(user);
            return user.getId();
        });
    }

    private VoucherAdminService voucherAdmin(Session session) {
        return new VoucherAdminService(repository(session), new OrderActorResolver(mock(CartOwnerResolver.class), session));
    }

    @Test
    void failureAfterFlushRollsBackStockQuoteOrderAndReceipt() {
        UUID product = product(10); Quote quote = quote(product); UUID id = UUID.randomUUID();
        tx(session -> { repository(session).saveQuote(quote); return null; });
        assertThrows(OrderException.class, () -> tx(session -> {
            OrderRepository repo = repository(session);
            Map<UUID, Integer> quantities = Map.of(product, 2);
            repo.lockStock(quantities);
            repo.reserveStock(quantities);
            repo.create(id, quote, PaymentMethod.COD, OrderStatus.PENDING_CONFIRMATION, "customer@example.test", NOW.plusSeconds(600));
            repo.remember(quote.customerId(), "rollback-123", new PlaceRequest(quote.id(), PaymentMethod.COD), id);
            session.flush();
            // Deliberately fail after SQL has been flushed, before the transaction commits.
            repo.lockQuote(quote.id(), quote.customerId());
            return null;
        }));
        tx(session -> {
            OrderRepository repo = repository(session);
            assertEquals(0, session.find(Product.class, product).getReservedQuantity());
            assertNotNull(repo.lockQuote(quote.id(), quote.customerId()));
            assertThrows(OrderException.class, () -> repo.get(id, false));
            assertTrue(repo.findOrderByIdempotencyKey(quote.customerId(), "rollback-123").isEmpty());
            return null;
        });
    }

    @Test
    void pessimisticProductLockPreventsConcurrentOverselling() throws Exception {
        UUID product = product(1);
        Map<UUID, Integer> quantities = Map.of(product, 1);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> reserve = () -> {
            start.await();
            try {
                return tx(session -> {
                    OrderRepository repo = repository(session);
                    repo.lockStock(quantities);
                    repo.reserveStock(quantities);
                    return true;
                });
            }
            catch (OrderException rejected) { assertEquals("INSUFFICIENT_STOCK", rejected.code()); return false; }
        };
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = pool.submit(reserve), second = pool.submit(reserve); start.countDown();
            assertEquals(1, (first.get(15, TimeUnit.SECONDS) ? 1 : 0) + (second.get(15, TimeUnit.SECONDS) ? 1 : 0));
        }
        tx(session -> { assertEquals(1, session.find(Product.class, product).getReservedQuantity()); return null; });
    }

    @Test
    void checkoutReadsAndLocksMultipleStockRowsWithOneQueryEach() {
        UUID first = product(10), second = product(8);
        Map<UUID, Integer> quantities = Map.of(first, 2, second, 3);
        List<String> statements = new ArrayList<>();
        StatementInspector inspectSql = sql -> {
            statements.add(sql);
            return sql;
        };
        var inspected = factory.withOptions().statementInspector(inspectSql).openSession();
        tx(inspected, session -> {
            OrderRepository repo = repository(session);
            var quoted = repo.readStock(quantities);
            assertEquals(1, statements.size());
            assertFalse(statements.getFirst().contains("for update"));
            assertEquals(10, quoted.get(first).available());
            assertEquals(3, quoted.get(second).line().quantity());

            var locked = repo.lockStock(quantities);
            assertEquals(2, statements.size());
            assertTrue(statements.getLast().contains("for update"), statements.getLast());
            assertEquals(8, locked.get(second).available());
            repo.reserveStock(quantities);
            assertEquals(3, statements.size());
            assertTrue(statements.getLast().startsWith("update products"), statements.getLast());
            return null;
        });
        tx(session -> {
            assertEquals(2, session.find(Product.class, first).getReservedQuantity());
            assertEquals(3, session.find(Product.class, second).getReservedQuantity());
            assertEquals(1L, session.find(Product.class, first).getVersion());
            return null;
        });
    }

    @Test
    void versionColumnRejectsStaleEntityUpdates() {
        UUID id = create(quote(product(10)));
        try (Session first = factory.openSession(); Session second = factory.openSession()) {
            var firstTx = first.beginTransaction(); var secondTx = second.beginTransaction();
            OrderEntity current = first.find(OrderEntity.class, id);
            OrderEntity stale = second.find(OrderEntity.class, id);
            current.status = OrderStatus.CONFIRMED; firstTx.commit();
            stale.status = OrderStatus.CANCELLED;
            try {
                assertThrows(jakarta.persistence.OptimisticLockException.class, second::flush);
            } finally {
                secondTx.rollback();
            }
        }
        tx(session -> { assertEquals(OrderStatus.CONFIRMED, repository(session).get(id, false).status()); return null; });
    }

    private CartRepository carts(Session session) {
        JpaRepositoryFactory repositories = new JpaRepositoryFactory(session);
        return new CartRepository(repositories.getRepository(CartJpaRepository.class),
                repositories.getRepository(CartMergeReceiptJpaRepository.class),
                repositories.getRepository(CartAddOperationJpaRepository.class), mock(UserRepository.class));
    }

    private OrderService service(Session session) {
        return service(session, CLOCK);
    }

    private OrderService service(Session session, Clock clock) {
        OrderActorResolver actors = new OrderActorResolver(mock(CartOwnerResolver.class), session);
        return new OrderService(repository(session), carts(session), actors, mock(ApplicationEventPublisher.class), clock);
    }

    @Test
    void checkoutPersistsTheSelectedPackAndKeepsOverlappingLooseItemsAndOtherPacks() {
        UUID ram = product(10), monitor = product(10);
        UUID pack = UUID.randomUUID(), otherPack = UUID.randomUUID();
        UUID customer = tx(session -> {
            User user = new User(UUID.randomUUID() + "@example.test", "hash", "Customer", "+84912345678");
            session.persist(user);
            CartEntity cart = new CartEntity(UUID.randomUUID(), user.getId());
            cart.syncItems(Map.of(ram, 2));
            session.persist(cart);
            session.flush();
            var stored = carts(session).lock(user.getId());
            stored.packs().put(pack, List.of(ram, monitor));
            stored.packs().put(otherPack, List.of(ram, monitor));
            stored.incrementVersion();
            carts(session).save(stored);
            return user.getId();
        });

        Quote quote = tx(session -> service(session).quote(customer, new QuoteRequest(1,
                new Shipping("Customer", "0912345678", "Thành phố Hồ Chí Minh", "Phường Bến Nghé", "123 Nguyễn Huệ", "Quận 1"),
                List.of(), ShippingMethod.EXPRESS, null, PaymentMethod.COD, List.of(pack), Map.of(), Map.of(pack, 2))));
        assertEquals(Map.of(pack, List.of(ram, monitor)), quote.selectedPacks());
        assertEquals(2, quote.items().size());
        assertTrue(quote.items().stream().allMatch(line -> line.quantity() == 2));
        var draft = tx(session -> service(session).checkoutDraft(customer, quote.id()));
        assertEquals(quote.id(), draft.quote().id());
        assertEquals(List.of(pack), draft.request().selectedPackIds());
        assertEquals(Map.of(pack, 2), draft.request().selectedPackQuantities());
        assertEquals("123 Nguyễn Huệ", draft.request().shipping().addressLine());
        assertNull(draft.request().voucherCode());
        assertEquals(List.of(quote.id()), tx(session -> service(session).listCheckoutDrafts(customer, 0)
                .items().stream().map(CheckoutDraftSummary::id).toList()));
        UUID otherCustomer = voucherActor("CUSTOMER");
        assertTrue(tx(session -> service(session).listCheckoutDrafts(otherCustomer, 0)).items().isEmpty());
        assertEquals("ORDER_NOT_FOUND", assertThrows(OrderException.class, () ->
                tx(session -> service(session).checkoutDraft(otherCustomer, quote.id()))).code());
        var request = new PlaceRequest(quote.id(), PaymentMethod.COD);
        var placed = tx(session -> service(session).place(customer, "custom-pc-checkout", request));
        assertEquals(2, placed.items().size());
        assertTrue(tx(session -> service(session).listCheckoutDrafts(customer, 0)).items().isEmpty());

        tx(session -> {
            var remaining = carts(session).read(customer);
            assertEquals(Map.of(ram, 2), remaining.quantities());
            assertEquals(Map.of(otherPack, List.of(ram, monitor)), remaining.packs());
            assertEquals(2, session.find(Product.class, ram).getReservedQuantity());
            assertEquals(2, session.find(Product.class, monitor).getReservedQuantity());
            return null;
        });
    }

    @Test
    void replacementKeepsOneActiveDraftAndExpiryCancelsWithoutReservingInventory() {
        UUID product = product(10);
        UUID customer = voucherActor("CUSTOMER");
        tx(session -> {
            CartEntity cart = new CartEntity(UUID.randomUUID(), customer);
            cart.setVersion(3);
            cart.syncItems(Map.of(product, 1));
            session.persist(cart);
            return null;
        });
        Shipping shipping = new Shipping("Customer", "0912345678", "Thành phố Hồ Chí Minh", "Phường Bến Nghé", "123 Nguyễn Huệ", "Quận 1");
        Quote original = tx(session -> service(session).quote(customer, new QuoteRequest(3, shipping)));
        Quote changed = tx(session -> service(session).quote(customer, new QuoteRequest(3, shipping, List.of(product),
                ShippingMethod.EXPRESS, null, PaymentMethod.COD, List.of(), Map.of(product, 3), Map.of(), original.id())));

        assertEquals(List.of(changed.id()), tx(session -> service(session).listCheckoutDrafts(customer, 0)
                .items().stream().map(CheckoutDraftSummary::id).toList()));
        assertEquals("QUOTE_USED", assertThrows(OrderException.class, () ->
                tx(session -> service(session).checkoutDraft(customer, original.id()))).code());

        Clock afterDeadline = Clock.fixed(changed.expiresAt(), ZoneOffset.UTC);
        assertTrue(tx(session -> service(session, afterDeadline).listCheckoutDrafts(customer, 0)).items().getFirst().expired());
        assertEquals("QUOTE_EXPIRED", assertThrows(OrderException.class, () ->
                tx(session -> service(session, afterDeadline).checkoutDraft(customer, changed.id()))).code());
        assertEquals("QUOTE_EXPIRED", assertThrows(OrderException.class, () -> tx(session -> service(session, afterDeadline)
                .place(customer, "expired-draft", new PlaceRequest(changed.id(), PaymentMethod.COD)))).code());

        tx(session -> {
            assertEquals(0, session.find(Product.class, product).getReservedQuantity());
            assertEquals(Map.of(product, 1), carts(session).read(customer).quantities());
            assertTrue(repository(session).list(customer, 0).isEmpty());
            return null;
        });
    }

    @Test
    void increasingQuantityInCheckoutDeductsOnlyOriginalCartQuantity() {
        UUID product = product(10);
        UUID customer = tx(session -> {
            User user = new User(UUID.randomUUID() + "@example.test", "hash", "Customer", "+84912345678");
            session.persist(user);
            CartEntity cart = new CartEntity(UUID.randomUUID(), user.getId());
            cart.setVersion(3);
            cart.syncItems(Map.of(product, 1));
            session.persist(cart);
            return user.getId();
        });
        Quote quote = tx(session -> service(session).quote(customer, new QuoteRequest(3,
                new Shipping("Customer", "0912345678", "Thành phố Hồ Chí Minh", "Phường Bến Nghé", "123 Nguyễn Huệ", "Quận 1"),
                List.of(product), ShippingMethod.EXPRESS, null, PaymentMethod.COD, List.of(), Map.of(product, 3))));
        assertEquals(3, quote.items().getFirst().quantity());
        assertEquals(Map.of(product, 1), tx(session -> carts(session).read(customer).quantities()));

        tx(session -> {
            var cart = carts(session).lock(customer);
            cart.quantities().put(product, 2);
            cart.incrementVersion();
            carts(session).save(cart);
            return null;
        });
        Order order = tx(session -> service(session).place(customer, "checkout-increased-quantity",
                new PlaceRequest(quote.id(), PaymentMethod.COD)));
        assertEquals(3, order.items().getFirst().quantity());
        tx(session -> {
            assertEquals(Map.of(product, 1), carts(session).read(customer).quantities());
            assertEquals(3, session.find(Product.class, product).getReservedQuantity());
            return null;
        });
    }

    @Test
    void completeJpaCheckoutDeductsOnlyPurchasedQuantityAndReplaysWithoutSideEffects() {
        UUID product = product(10), unselected = product(10);
        UUID customer = tx(session -> {
            User user = new User(UUID.randomUUID() + "@example.test", "hash", "Customer", "+84912345678");
            session.persist(user);
            CartEntity cart = new CartEntity(UUID.randomUUID(), user.getId());
            cart.setVersion(3); cart.syncItems(Map.of(product, 3, unselected, 1));
            session.persist(cart);
            return user.getId();
        });
        Quote preview = tx(session -> service(session).quote(customer, new QuoteRequest(3,
                new Shipping("Customer", "0912345678", "Thành phố Hồ Chí Minh", "Phường Bến Nghé", "123 Nguyễn Huệ", "Quận 1"),
                List.of(product), ShippingMethod.EXPRESS, null, PaymentMethod.COD, List.of(), Map.of(product, 2))));
        assertEquals(2, preview.items().getFirst().quantity());
        // Another tab adds one more unit after the quote. Checkout must preserve that extra unit.
        tx(session -> {
            CartEntity cart = session.createQuery("select c from CartEntity c where c.userId = :id", CartEntity.class)
                    .setParameter("id", customer).getSingleResult();
            cart.syncItems(Map.of(product, 4, unselected, 1)); cart.setVersion(4);
            return null;
        });
        PlaceRequest request = new PlaceRequest(preview.id(), PaymentMethod.COD);
        Order placed = tx(session -> service(session).place(customer, "checkout-jpa-123", request));
        Order replayed = tx(session -> service(session).place(customer, "checkout-jpa-123", request));
        assertEquals(placed.id(), replayed.id());
        tx(session -> {
            CartEntity cart = session.createQuery("select c from CartEntity c where c.userId = :id", CartEntity.class)
                    .setParameter("id", customer).getSingleResult();
            assertEquals(5, cart.getVersion());
            assertEquals(Map.of(product, 2, unselected, 1), carts(session).lock(customer).quantities());
            assertEquals(2, session.find(Product.class, product).getReservedQuantity());
            assertEquals(0, session.find(Product.class, unselected).getReservedQuantity());
            assertEquals(1, repository(session).list(customer, 0).size());
            assertEquals(1, repository(session).get(placed.id(), false).history().size());
            return null;
        });
    }
}
