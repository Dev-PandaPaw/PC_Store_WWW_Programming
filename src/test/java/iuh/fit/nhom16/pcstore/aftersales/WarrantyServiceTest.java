package iuh.fit.nhom16.pcstore.aftersales;

import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyImageStorage;
import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyNotification;
import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyNotificationListener;
import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyService;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyEntities.*;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyIssueType;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyServiceMethod;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyStatus;
import iuh.fit.nhom16.pcstore.aftersales.infrastructure.WarrantyEventRepository;
import iuh.fit.nhom16.pcstore.aftersales.infrastructure.WarrantyImageRepository;
import iuh.fit.nhom16.pcstore.aftersales.infrastructure.WarrantyRequestRepository;
import iuh.fit.nhom16.pcstore.aftersales.web.dto.WarrantyDtos.*;
import iuh.fit.nhom16.pcstore.catalog.domain.Category;
import iuh.fit.nhom16.pcstore.catalog.domain.CategoryWarrantyPolicy;
import iuh.fit.nhom16.pcstore.identity.domain.User;
import iuh.fit.nhom16.pcstore.identity.infrastructure.UserRepository;
import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.*;
import iuh.fit.nhom16.pcstore.sales.exception.OrderException;
import iuh.fit.nhom16.pcstore.sales.model.OrderStatus;
import iuh.fit.nhom16.pcstore.sales.repository.OrderRepository;
import iuh.fit.nhom16.pcstore.sales.security.OrderActorResolver;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class WarrantyServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final Map<UUID, WarrantyRequestEntity> requestStore = new LinkedHashMap<>();
    private final List<WarrantyImageEntity> imageStore = new ArrayList<>();
    private final List<WarrantyEventEntity> eventStore = new ArrayList<>();
    private final Map<UUID, Order> orderStore = new LinkedHashMap<>();
    private final List<WarrantyNotification> publishedEvents = new ArrayList<>();

    private UUID customerId;
    private UUID adminId;
    private UUID orderId;
    private UUID productId;
    private WarrantyService service;
    private java.util.function.Function<Clock, WarrantyService> serviceFactory;

    @BeforeEach
    void setUp() {
        customerId = UUID.randomUUID();
        adminId = UUID.randomUUID();
        orderId = UUID.randomUUID();
        productId = UUID.randomUUID();

        Order deliveredOrder = new Order(
                orderId,
                "PC-ABCD1234EFGH5678",
                customerId,
                "buyer@example.com",
                "Huỳnh Đoàn Nhân",
                "0913407875",
                "5/12, Phường 12, Quận Bình Thạnh, Thành phố Hồ Chí Minh",
                79, 765, 26890,
                ShippingMethod.EXPRESS,
                PaymentMethod.VNPAY,
                OrderStatus.COMPLETED,
                "PAID",
                "CONSUMED",
                3L,
                NOW.plusSeconds(3600),
                Instant.parse("2026-11-01T08:00:00Z"),
                new BigDecimal("10000000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null,
                null,
                BigDecimal.ZERO,
                new BigDecimal("10000000"),
                List.of(new Line(productId, "RAM Kingston Fury 16GB", "RAM-KF-16G", new BigDecimal("5000000"), 2, 24)),
                List.of(
                        new History("SHIPPING", "DELIVERED", adminId, "Đã giao", Instant.parse("2026-11-10T05:00:00Z")),
                        new History("DELIVERED", "COMPLETED", adminId, "Hoàn tất", Instant.parse("2026-11-12T05:00:00Z"))
                )
        );
        orderStore.put(orderId, deliveredOrder);

        WarrantyRequestRepository reqRepo = (WarrantyRequestRepository) Proxy.newProxyInstance(
                WarrantyRequestRepository.class.getClassLoader(),
                new Class<?>[]{WarrantyRequestRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findByCustomerIdOrderByCreatedAtDesc" -> {
                        UUID cid = (UUID) args[0];
                        yield requestStore.values().stream()
                                .filter(r -> cid.equals(r.getCustomerId()))
                                .sorted(Comparator.comparing(WarrantyRequestEntity::getCreatedAt).reversed())
                                .toList();
                    }
                    case "findById" -> Optional.ofNullable(requestStore.get(args[0]));
                    case "findByIdAndCustomerId" -> {
                        UUID id = (UUID) args[0];
                        UUID cid = (UUID) args[1];
                        WarrantyRequestEntity found = requestStore.get(id);
                        yield found != null && cid.equals(found.getCustomerId()) ? Optional.of(found) : Optional.empty();
                    }
                    case "findByRequestCodeIgnoreCaseAndCustomerId" -> {
                        String code = (String) args[0];
                        UUID cid = (UUID) args[1];
                        yield requestStore.values().stream()
                                .filter(r -> cid.equals(r.getCustomerId()) && code.equalsIgnoreCase(r.getRequestCode()))
                                .findFirst();
                    }
                    case "findByOrderIdIn" -> {
                        @SuppressWarnings("unchecked")
                        Collection<UUID> ids = (Collection<UUID>) args[0];
                        yield requestStore.values().stream().filter(r -> ids.contains(r.getOrderId())).toList();
                    }
                    case "findByOrderIdAndProductId" -> {
                        UUID oid = (UUID) args[0];
                        UUID pid = (UUID) args[1];
                        yield requestStore.values().stream()
                                .filter(r -> oid.equals(r.getOrderId()) && pid.equals(r.getProductId()))
                                .toList();
                    }
                    case "searchForAdmin" -> {
                        WarrantyStatus st = (WarrantyStatus) args[0];
                        String q = (String) args[1];
                        String shortPrefix = (String) args[2];
                        String shortSuffix = (String) args[3];
                        String pref = shortPrefix != null ? shortPrefix.replace("%", "") : null;
                        String suf = shortSuffix != null ? shortSuffix.replace("%", "") : null;
                        yield requestStore.values().stream()
                                .filter(r -> st == null || r.getStatus() == st)
                                .filter(r -> q == null || r.getRequestCode().toLowerCase().contains(q.toLowerCase())
                                        || r.getOrderCodeSnapshot().toLowerCase().contains(q.toLowerCase())
                                        || (pref != null && suf != null
                                        && r.getOrderCodeSnapshot().toUpperCase().startsWith(pref)
                                        && r.getOrderCodeSnapshot().toUpperCase().endsWith(suf)))
                                .sorted(Comparator.comparing(WarrantyRequestEntity::getCreatedAt).reversed())
                                .toList();
                    }
                    case "save", "saveAndFlush" -> {
                        WarrantyRequestEntity entity = (WarrantyRequestEntity) args[0];
                        if (entity.getId() == null) entity.setId(UUID.randomUUID());
                        requestStore.put(entity.getId(), entity);
                        yield entity;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );

        WarrantyImageRepository imgRepo = (WarrantyImageRepository) Proxy.newProxyInstance(
                WarrantyImageRepository.class.getClassLoader(),
                new Class<?>[]{WarrantyImageRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findByWarrantyRequestIdOrderByCreatedAtAsc" -> {
                        UUID rid = (UUID) args[0];
                        yield imageStore.stream().filter(i -> rid.equals(i.getWarrantyRequestId())).toList();
                    }
                    case "save" -> {
                        WarrantyImageEntity img = (WarrantyImageEntity) args[0];
                        imageStore.add(img);
                        yield img;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );

        AtomicLong seq = new AtomicLong(1);
        WarrantyEventRepository evRepo = (WarrantyEventRepository) Proxy.newProxyInstance(
                WarrantyEventRepository.class.getClassLoader(),
                new Class<?>[]{WarrantyEventRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findByWarrantyRequestIdOrderByIdAsc" -> {
                        UUID rid = (UUID) args[0];
                        yield eventStore.stream().filter(e -> rid.equals(e.getWarrantyRequestId())).toList();
                    }
                    case "save" -> {
                        WarrantyEventEntity ev = (WarrantyEventEntity) args[0];
                        ev.setId(seq.getAndIncrement());
                        eventStore.add(ev);
                        yield ev;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );

        OrderRepository orderRepo = new OrderRepository(null, Clock.fixed(NOW, ZoneOffset.UTC)) {
            @Override
            public Order get(UUID id, boolean lock) {
                Order found = orderStore.get(id);
                if (found == null) throw OrderException.missing();
                return found;
            }

            @Override
            public List<Order> deliveredOrCompletedOrders(UUID customer) {
                return orderStore.values().stream()
                        .filter(o -> customer.equals(o.customerId()))
                        .filter(o -> o.status() == OrderStatus.DELIVERED || o.status() == OrderStatus.COMPLETED)
                        .toList();
            }

            @Override
            public Optional<Order> findByCodeForCustomer(UUID customer, String code) {
                Optional<Order> exact = orderStore.values().stream()
                        .filter(o -> customer.equals(o.customerId()) && code.equalsIgnoreCase(o.code()))
                        .findFirst();
                if (exact.isPresent()) return exact;
                return OrderRepository.parseShortOrderCodeAffixes(code).flatMap(affixes -> {
                    String prefix = affixes[0].replace("%", "");
                    String suffix = affixes[1].replace("%", "");
                    return orderStore.values().stream()
                            .filter(o -> customer.equals(o.customerId()))
                            .filter(o -> o.code().toUpperCase(Locale.ROOT).startsWith(prefix)
                                    && o.code().toUpperCase(Locale.ROOT).endsWith(suffix))
                            .findFirst();
                });
            }
        };

        OrderActorResolver actors = new OrderActorResolver(null, null, null) {
            @Override
            public Account require(UUID id, String role) {
                if ("ADMIN".equals(role) && adminId.equals(id)) {
                    return new Account(adminId, "Admin", "admin@pcstore.vn", "0900000000", true, List.of("ADMIN"));
                }
                if ("CUSTOMER".equals(role) && customerId.equals(id)) {
                    return new Account(customerId, "Huỳnh Đoàn Nhân", "buyer@example.com", "0913407875", true, List.of("CUSTOMER"));
                }
                throw OrderException.missing();
            }
        };

        UserRepository userRepo = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> {
                    if ("findById".equals(method.getName())) {
                        User u = new User("buyer@example.com", "hash", "Huỳnh Đoàn Nhân", "0913407875");
                        u.setId(customerId);
                        return Optional.of(u);
                    }
                    throw new UnsupportedOperationException(method.getName());
                }
        );

        ApplicationEventPublisher publisher = event -> {
            if (event instanceof WarrantyNotification n) {
                publishedEvents.add(n);
            }
        };

        serviceFactory = testClock -> new WarrantyService(reqRepo, imgRepo, evRepo, orderRepo, actors, userRepo, publisher, testClock);
        service = serviceFactory.apply(Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void fullCustomerCreationQuantityEnforcementAndAdminWorkflow() {
        List<EligibleWarrantyItem> eligible = service.listEligibleItems(customerId);
        assertEquals(1, eligible.size());
        EligibleWarrantyItem item = eligible.getFirst();
        assertTrue(item.warrantyActive());
        assertEquals(24, item.warrantyMonths());
        assertEquals(2, item.remainingWarrantyQuantity());
        assertEquals(Instant.parse("2026-11-10T05:00:00Z"), item.warrantyStartAt());

        WarrantyRequestDetail created = service.createRequest(customerId, new CreateWarrantyRequest(
                orderId,
                productId,
                2,
                "SN-RAM-001",
                WarrantyIssueType.HARDWARE_DEFECT,
                "Máy bị màn hình xanh ngẫu nhiên khi chạy XMP 3200MHz",
                WarrantyServiceMethod.COURIER,
                "Huỳnh Đoàn Nhân",
                "+84913407875",
                "5/12 Đường Nơ Trang Long, Phường 12, Quận Bình Thạnh, TP.HCM",
                List.of("/api/warranties/images/11111111-1111-1111-1111-111111111111.jpg")
        ));

        assertTrue(created.requestCode().startsWith("BH-"));
        assertEquals(WarrantyStatus.SUBMITTED, created.status());
        assertEquals("0913407875", created.contactPhone());
        assertEquals(1, created.imageUrls().size());
        assertEquals(1, publishedEvents.size());
        assertEquals(WarrantyStatus.SUBMITTED, publishedEvents.getFirst().status());

        // Cannot exceed purchased quantity while ticket is still open
        OrderException exceeded = assertThrows(OrderException.class, () -> service.createRequest(customerId,
                new CreateWarrantyRequest(
                        orderId, productId, 1, null, WarrantyIssueType.NO_POWER,
                        "Lỗi thêm thanh còn lại", WarrantyServiceMethod.STORE_PICKUP,
                        "Nhân", "0913407875", null, List.of()
                )));
        assertEquals("WARRANTY_QUANTITY_EXCEEDED", exceeded.code());

        // Lookup by requestCode and orderCode
        WarrantyLookupResult lookup = service.lookup(customerId, created.requestCode());
        assertEquals(1, lookup.requests().size());

        // Admin transitions SUBMITTED -> APPROVED -> RECEIVED -> IN_PROGRESS -> RESOLVED -> COMPLETED
        WarrantyRequestDetail approved = service.transitionForAdmin(adminId, created.id(), new AdminWarrantyTransitionRequest(
                created.version(), WarrantyStatus.APPROVED, "SN-RAM-001-VERIFIED",
                "Đã kiểm tra hóa đơn", null, "Duyệt tiếp nhận bảo hành qua đơn vị vận chuyển"
        ));
        assertEquals(WarrantyStatus.APPROVED, approved.status());
        assertEquals(2, publishedEvents.size());

        // Stale version conflict check
        OrderException conflict = assertThrows(OrderException.class, () -> service.transitionForAdmin(adminId, created.id(),
                new AdminWarrantyTransitionRequest(99L, WarrantyStatus.RECEIVED, null, null, null, "Nhận hàng")));
        assertEquals("VERSION_CONFLICT", conflict.code());

        WarrantyRequestDetail received = service.transitionForAdmin(adminId, created.id(), new AdminWarrantyTransitionRequest(
                approved.version(), WarrantyStatus.RECEIVED, null, null, null, "Kho kỹ thuật đã nhận hàng"
        ));
        WarrantyRequestDetail repairing = service.transitionForAdmin(adminId, created.id(), new AdminWarrantyTransitionRequest(
                received.version(), WarrantyStatus.IN_PROGRESS, null, null, null, "Đang test RAM trên bench"
        ));
        WarrantyRequestDetail resolved = service.transitionForAdmin(adminId, created.id(), new AdminWarrantyTransitionRequest(
                repairing.version(), WarrantyStatus.RESOLVED, null, null, "Đổi mới cặp RAM Kingston chính hãng", "Hoàn tất xử lý đổi mới"
        ));
        WarrantyRequestDetail completed = service.transitionForAdmin(adminId, created.id(), new AdminWarrantyTransitionRequest(
                resolved.version(), WarrantyStatus.COMPLETED, null, null, null, "Đã giao trả lại cho khách hàng"
        ));
        assertEquals(WarrantyStatus.COMPLETED, completed.status());
        assertEquals(6, completed.events().size());
        assertEquals(WarrantyStatus.COMPLETED, publishedEvents.getLast().status());
    }

    @Test
    void imageStorageAndNotificationListenerWorkSafely(@TempDir Path tempDir) throws Exception {
        WarrantyImageStorage storage = new WarrantyImageStorage(tempDir.toString());

        byte[] validPng = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 1};
        MockMultipartFile pngFile = new MockMultipartFile("file", "proof.png", "image/png", validPng);
        String url = storage.store(pngFile);
        assertTrue(url.startsWith("/api/warranties/images/"));
        String filename = url.substring("/api/warranties/images/".length());
        WarrantyImageStorage.StoredImage loaded = storage.load(filename);
        assertArrayEquals(validPng, loaded.bytes());

        MockMultipartFile fakeHtml = new MockMultipartFile("file", "xss.html", "text/html", "<script>alert(1)</script>".getBytes());
        assertThrows(OrderException.class, () -> storage.store(fakeHtml));
        assertThrows(OrderException.class, () -> storage.load("../etc/passwd"));

        assertDoesNotThrow(() -> service.verifyCustomer(customerId));
        assertThrows(OrderException.class, () -> service.verifyCustomer(adminId));
        Transactional verifyTx = WarrantyService.class
                .getMethod("verifyCustomer", UUID.class)
                .getAnnotation(Transactional.class);
        assertNotNull(verifyTx);
        assertTrue(verifyTx.readOnly());

        AtomicReference<String> subjectRef = new AtomicReference<>();
        JavaMailSenderImpl workingSender = new JavaMailSenderImpl() {
            @Override
            public void send(MimeMessage mimeMessage) {
                try {
                    subjectRef.set(mimeMessage.getSubject());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        };
        var env = new MockEnvironment();
        env.setActiveProfiles("local");

        WarrantyNotification event = new WarrantyNotification(
                UUID.randomUUID(), "BH-1234ABCD", "buyer@example.com", "Nhân",
                "PC-ORDER01", "RAM <16GB>", 1, WarrantyServiceMethod.STORE_PICKUP,
                WarrantyStatus.APPROVED, "Mời bạn mang tới showroom", null, NOW.plusSeconds(86400)
        );
        new WarrantyNotificationListener(providerOf(workingSender), env, "store@example.com", "pass", "http://localhost:5173")
                .send(event);
        assertNotNull(subjectRef.get());
        assertTrue(subjectRef.get().contains("BH-1234ABCD"));

        JavaMailSenderImpl failingSender = new JavaMailSenderImpl() {
            @Override
            public void send(MimeMessage mimeMessage) {
                throw new MailSendException("SMTP down");
            }
        };
        assertDoesNotThrow(() -> new WarrantyNotificationListener(
                providerOf(failingSender), env, "store@example.com", "pass", "http://localhost:5173").send(event));
    }

    @Test
    void warrantyUsesDeliveredAtRoundsExpiryToEndOfDayVnAndResolvesCategoryDefaults() {
        ZoneId vn = ZoneId.of("Asia/Ho_Chi_Minh");
        Instant delivered = ZonedDateTime.of(2026, 11, 26, 15, 55, 53, 0, vn).toInstant();
        Instant createdAt = ZonedDateTime.of(2026, 11, 25, 9, 0, 0, 0, vn).toInstant();
        UUID customOrderId = UUID.randomUUID();
        UUID mouseId = UUID.randomUUID();

        orderStore.put(customOrderId, new Order(
                customOrderId, "PC-8c21491d265f4854b4cb1b7c9e54f59e", customerId, "buyer@example.com",
                "Huỳnh Đoàn Nhân", "0913407875", "5/12 Nơ Trang Long", 79, 765, 26890,
                ShippingMethod.EXPRESS, PaymentMethod.VNPAY, OrderStatus.DELIVERED, "PAID", "CONSUMED", 2L,
                NOW.plusSeconds(3600), createdAt, delivered,
                new BigDecimal("920000"), BigDecimal.ZERO, BigDecimal.ZERO, null, null, BigDecimal.ZERO,
                new BigDecimal("920000"),
                List.of(new Line(mouseId, "Chuột Logitech G502 Hero", "PIXEL-gear-logitech-g502-hero",
                        new BigDecimal("920000"), 1, 24)),
                List.of()
        ));

        WarrantyLookupResult shortLookup = service.lookup(customerId, "PC-8C21-F59E");
        assertEquals(1, shortLookup.items().size());
        EligibleWarrantyItem mouseItem = shortLookup.items().getFirst();
        assertEquals(delivered, mouseItem.warrantyStartAt());
        Instant expectedExpiry = ZonedDateTime.of(2028, 11, 26, 23, 59, 59, 0, vn).toInstant();
        assertEquals(expectedExpiry, mouseItem.warrantyExpiresAt());
        assertTrue(mouseItem.warrantyActive());

        // Boundary check at 23:59:59 VN vs 00:00:00 next day through WarrantyService
        WarrantyService atBoundary = serviceFactory.apply(Clock.fixed(expectedExpiry, ZoneOffset.UTC));
        assertTrue(atBoundary.lookup(customerId, "PC-8C21-F59E").items().getFirst().warrantyActive());

        WarrantyService afterMidnight = serviceFactory.apply(Clock.fixed(expectedExpiry.plusSeconds(1), ZoneOffset.UTC));
        assertFalse(afterMidnight.lookup(customerId, "PC-8C21-F59E").items().getFirst().warrantyActive());
        OrderException expiredAtMidnight = assertThrows(OrderException.class, () -> afterMidnight.createRequest(
                customerId,
                new CreateWarrantyRequest(
                        customOrderId, mouseId, 1, null, WarrantyIssueType.HARDWARE_DEFECT,
                        "Kiểm tra hết hạn sau 23:59:59 giờ Việt Nam", WarrantyServiceMethod.STORE_PICKUP,
                        "Huỳnh Đoàn Nhân", "0913407875", null, List.of()
                )));
        assertEquals("WARRANTY_EXPIRED", expiredAtMidnight.code());

        // Admin short order code search check
        WarrantyRequestDetail createdForMouse = service.createRequest(customerId, new CreateWarrantyRequest(
                customOrderId, mouseId, 1, null, WarrantyIssueType.HARDWARE_DEFECT,
                "Chuột bị double click nút trái sau khi dùng", WarrantyServiceMethod.STORE_PICKUP,
                "Huỳnh Đoàn Nhân", "0913407875", null, List.of()
        ));
        WarrantyAdminPage adminSearch = service.listForAdmin(adminId, "PC-8C21-F59E", null, 0);
        assertEquals(1, adminSearch.items().size());
        assertEquals(createdForMouse.requestCode(), adminSearch.items().getFirst().requestCode());

        assertEquals((short) 12, CategoryWarrantyPolicy.defaultMonthsForCategory("case"));
        assertEquals((short) 24, CategoryWarrantyPolicy.defaultMonthsForCategory("mouse"));
        assertEquals((short) 24, CategoryWarrantyPolicy.defaultMonthsForCategory("keyboard"));
        assertEquals((short) 24, CategoryWarrantyPolicy.defaultMonthsForCategory("cooling"));
        assertEquals((short) 24, CategoryWarrantyPolicy.defaultMonthsForCategory("pc-office"));
        assertEquals((short) 36, CategoryWarrantyPolicy.defaultMonthsForCategory("pc-gaming"));
        assertEquals((short) 36, CategoryWarrantyPolicy.defaultMonthsForCategory("pc-workstation"));
        assertEquals((short) 36, CategoryWarrantyPolicy.defaultMonthsForCategory("cpu"));
        assertEquals((short) 36, CategoryWarrantyPolicy.defaultMonthsForCategory("mainboard"));
        assertEquals((short) 36, CategoryWarrantyPolicy.defaultMonthsForCategory("vga"));
        assertEquals((short) 36, CategoryWarrantyPolicy.defaultMonthsForCategory("monitor"));
        assertEquals((short) 36, CategoryWarrantyPolicy.defaultMonthsForCategory("psu"));
        assertEquals((short) 36, CategoryWarrantyPolicy.defaultMonthsForCategory("storage"));
        assertEquals((short) 60, CategoryWarrantyPolicy.defaultMonthsForCategory("ram"));

        Category ramCat = new Category();
        ramCat.setSlug("ram");
        assertEquals((short) 60, CategoryWarrantyPolicy.resolveWarrantyMonths((short) 0, ramCat));
        assertEquals((short) 60, CategoryWarrantyPolicy.resolveWarrantyMonths(null, ramCat));
        assertEquals((short) 36, CategoryWarrantyPolicy.resolveWarrantyMonths((short) 36, ramCat));
    }

    private static ObjectProvider<JavaMailSender> providerOf(JavaMailSender sender) {
        return new ObjectProvider<>() {
            @Override public JavaMailSender getObject(Object... args) { return sender; }
            @Override public JavaMailSender getIfAvailable() { return sender; }
            @Override public JavaMailSender getIfUnique() { return sender; }
            @Override public JavaMailSender getObject() { return sender; }
            @Override public Iterator<JavaMailSender> iterator() { return List.of(sender).iterator(); }
        };
    }
}
