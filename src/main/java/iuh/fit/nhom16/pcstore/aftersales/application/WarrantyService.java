package iuh.fit.nhom16.pcstore.aftersales.application;

import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyEntities.*;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyServiceMethod;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyStatus;
import iuh.fit.nhom16.pcstore.aftersales.infrastructure.WarrantyEventRepository;
import iuh.fit.nhom16.pcstore.aftersales.infrastructure.WarrantyImageRepository;
import iuh.fit.nhom16.pcstore.aftersales.infrastructure.WarrantyRequestRepository;
import iuh.fit.nhom16.pcstore.aftersales.web.dto.WarrantyDtos.*;
import iuh.fit.nhom16.pcstore.identity.application.AuthService;
import iuh.fit.nhom16.pcstore.identity.domain.User;
import iuh.fit.nhom16.pcstore.identity.infrastructure.UserRepository;
import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.*;
import iuh.fit.nhom16.pcstore.sales.exception.OrderException;
import iuh.fit.nhom16.pcstore.sales.model.OrderStatus;
import iuh.fit.nhom16.pcstore.sales.repository.OrderRepository;
import iuh.fit.nhom16.pcstore.sales.security.OrderActorResolver;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
public class WarrantyService {

    private static final int ADMIN_PAGE_SIZE = 20;
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_VN = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(VIETNAM_ZONE);

    private final WarrantyRequestRepository requestRepository;
    private final WarrantyImageRepository imageRepository;
    private final WarrantyEventRepository eventRepository;
    private final OrderRepository orderRepository;
    private final OrderActorResolver actors;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public WarrantyService(
            WarrantyRequestRepository requestRepository,
            WarrantyImageRepository imageRepository,
            WarrantyEventRepository eventRepository,
            OrderRepository orderRepository,
            OrderActorResolver actors,
            UserRepository userRepository,
            ApplicationEventPublisher events,
            Clock clock
    ) {
        this.requestRepository = requestRepository;
        this.imageRepository = imageRepository;
        this.eventRepository = eventRepository;
        this.orderRepository = orderRepository;
        this.actors = actors;
        this.userRepository = userRepository;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public void verifyCustomer(UUID actorId) {
        actors.require(actorId, "CUSTOMER");
    }

    @Transactional(readOnly = true)
    public List<EligibleWarrantyItem> listEligibleItems(UUID actorId) {
        actors.require(actorId, "CUSTOMER");
        List<Order> orders = orderRepository.deliveredOrCompletedOrders(actorId);
        return buildEligibleItemsForOrders(orders);
    }

    @Transactional(readOnly = true)
    public WarrantyLookupResult lookup(UUID actorId, String rawQuery) {
        actors.require(actorId, "CUSTOMER");
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            throw OrderException.badRequest("WARRANTY_QUERY_EMPTY", "Vui lòng nhập mã đơn hàng hoặc mã phiếu bảo hành để tra cứu.");
        }

        List<WarrantyRequestDetail> matchedRequests = new ArrayList<>();
        requestRepository.findByRequestCodeIgnoreCaseAndCustomerId(query, actorId)
                .ifPresent(entity -> matchedRequests.add(toDetail(entity)));

        List<EligibleWarrantyItem> matchedItems = List.of();
        Optional<Order> matchedOrder = orderRepository.findByCodeForCustomer(actorId, query);
        if (matchedOrder.isPresent()) {
            Order order = matchedOrder.get();
            if (isOrderEligibleForWarranty(order)) {
                matchedItems = buildEligibleItemsForOrders(List.of(order));
            }
            for (WarrantyRequestEntity req : requestRepository.findByOrderIdIn(List.of(order.id()))) {
                if (actorId.equals(req.getCustomerId())
                        && matchedRequests.stream().noneMatch(existing -> existing.id().equals(req.getId()))) {
                    matchedRequests.add(toDetail(req));
                }
            }
        }
        return new WarrantyLookupResult(query, matchedRequests, matchedItems);
    }

    @Transactional(readOnly = true)
    public List<WarrantyRequestSummary> listMyRequests(UUID actorId) {
        actors.require(actorId, "CUSTOMER");
        return requestRepository.findByCustomerIdOrderByCreatedAtDesc(actorId).stream()
                .map(WarrantyService::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public WarrantyRequestDetail getMyRequest(UUID actorId, UUID requestId) {
        actors.require(actorId, "CUSTOMER");
        WarrantyRequestEntity entity = requestRepository.findByIdAndCustomerId(requestId, actorId)
                .orElseThrow(OrderException::missing);
        return toDetail(entity);
    }

    public WarrantyRequestDetail createRequest(UUID actorId, CreateWarrantyRequest req) {
        Account account = actors.require(actorId, "CUSTOMER");
        Order order = orderRepository.get(req.orderId(), true);
        if (!actorId.equals(order.customerId())) {
            throw OrderException.missing();
        }
        if (!isOrderEligibleForWarranty(order)) {
            throw OrderException.conflict(
                    "ORDER_NOT_ELIGIBLE_FOR_WARRANTY",
                    "Chỉ có thể yêu cầu bảo hành cho đơn hàng đã giao hàng hoặc đã hoàn tất.");
        }

        Line line = order.items().stream()
                .filter(item -> item.productId().equals(req.productId()))
                .findFirst()
                .orElseThrow(() -> OrderException.badRequest(
                        "WARRANTY_PRODUCT_NOT_IN_ORDER",
                        "Sản phẩm được chọn không nằm trong đơn hàng này."));

        Instant now = clock.instant();
        Instant startAt = resolveWarrantyStartAt(order);
        Instant expiresAt = computeWarrantyExpiresAt(startAt, line.warrantyMonths());
        if (line.warrantyMonths() <= 0 || now.isAfter(expiresAt)) {
            throw OrderException.conflict(
                    "WARRANTY_EXPIRED",
                    "Sản phẩm \"" + line.name() + "\" đã hết thời hạn bảo hành (hạn: " + DATE_VN.format(expiresAt) + ").");
        }

        List<WarrantyRequestEntity> existingForProduct = requestRepository.findByOrderIdAndProductId(order.id(), line.productId());
        int openQty = sumOpenQuantity(existingForProduct);
        int remainingQty = Math.max(0, line.quantity() - openQty);
        if (req.quantity() > remainingQty) {
            throw OrderException.conflict(
                    "WARRANTY_QUANTITY_EXCEEDED",
                    "Số lượng còn có thể yêu cầu bảo hành cho sản phẩm này là " + remainingQty + " (đang có " + openQty + " sản phẩm trong phiếu bảo hành chưa đóng).");
        }

        String normalizedPhone = AuthService.normalizePhoneOrNull(req.contactPhone());
        if (!AuthService.isValidVnPhone(normalizedPhone)) {
            throw OrderException.badRequest("INVALID_CONTACT_PHONE", "Số điện thoại liên hệ bảo hành không đúng định dạng Việt Nam.");
        }

        String normalizedAddress = trimToNull(req.returnAddress(), 500);
        if (req.serviceMethod() == WarrantyServiceMethod.COURIER
                && (normalizedAddress == null || normalizedAddress.length() < 5)) {
            throw OrderException.badRequest("RETURN_ADDRESS_REQUIRED",
                    "Vui lòng cung cấp địa chỉ nhận/trả bảo hành (ít nhất 5 ký tự) khi chọn gửi qua vận chuyển.");
        }

        List<String> sanitizedImages = sanitizeImageUrls(req.imageUrls());

        WarrantyRequestEntity entity = new WarrantyRequestEntity();
        entity.setId(UUID.randomUUID());
        entity.setRequestCode(generateRequestCode());
        entity.setOrderId(order.id());
        entity.setProductId(line.productId());
        entity.setCustomerId(actorId);
        entity.setOrderCodeSnapshot(order.code());
        entity.setProductNameSnapshot(line.name());
        entity.setProductSkuSnapshot(line.sku());
        entity.setWarrantyMonthsSnapshot(line.warrantyMonths());
        entity.setWarrantyExpiresAt(expiresAt);
        entity.setQuantity(req.quantity());
        entity.setSerialNumber(trimToNull(req.serialNumber(), 100));
        entity.setIssueType(req.issueType());
        entity.setIssueDescription(req.issueDescription().trim());
        entity.setServiceMethod(req.serviceMethod());
        entity.setContactName(req.contactName().trim());
        entity.setContactPhone(normalizedPhone);
        entity.setReturnAddress(req.serviceMethod() == WarrantyServiceMethod.STORE_PICKUP
                ? (normalizedAddress != null ? normalizedAddress : "Nhận/trả trực tiếp tại Showroom PixelCore")
                : normalizedAddress);
        entity.setStatus(WarrantyStatus.SUBMITTED);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);

        WarrantyRequestEntity saved = requestRepository.saveAndFlush(entity);

        for (String url : sanitizedImages) {
            WarrantyImageEntity img = new WarrantyImageEntity();
            img.setId(UUID.randomUUID());
            img.setWarrantyRequestId(saved.getId());
            img.setImageUrl(url);
            img.setCreatedAt(now);
            imageRepository.save(img);
        }

        appendEvent(saved.getId(), null, WarrantyStatus.SUBMITTED, actorId,
                "Khách hàng gửi yêu cầu bảo hành: " + req.issueType().labelVi(), now);

        publishNotification(saved, order.email() != null ? order.email() : account.email(),
                "Khách hàng đã tạo yêu cầu bảo hành cho sản phẩm " + line.name() + ".");

        return toDetail(saved);
    }

    public WarrantyRequestDetail cancelRequest(UUID actorId, UUID requestId, CancelWarrantyRequest req) {
        Account account = actors.require(actorId, "CUSTOMER");
        WarrantyRequestEntity entity = requestRepository.findByIdAndCustomerId(requestId, actorId)
                .orElseThrow(OrderException::missing);
        WarrantyStatus previous = entity.getStatus();
        previous.requireTransition(WarrantyStatus.CANCELLED, false);

        Instant now = clock.instant();
        String reason = (req != null && req.reason() != null && !req.reason().isBlank())
                ? req.reason().trim()
                : "Khách hàng hủy yêu cầu bảo hành";

        entity.setStatus(WarrantyStatus.CANCELLED);
        entity.setUpdatedAt(now);
        WarrantyRequestEntity saved = requestRepository.saveAndFlush(entity);
        appendEvent(saved.getId(), previous, WarrantyStatus.CANCELLED, actorId, reason, now);
        return toDetail(saved);
    }

    @Transactional(readOnly = true)
    public WarrantyAdminPage listForAdmin(UUID actorId, String query, WarrantyStatus status, int page) {
        actors.require(actorId, "ADMIN");
        int safePage = Math.max(0, page);
        String trimmedQuery = (query == null || query.isBlank()) ? null : query.trim();
        Optional<String[]> shortAffixes = OrderRepository.parseShortOrderCodeAffixes(trimmedQuery);
        List<WarrantyRequestEntity> rows = requestRepository.searchForAdmin(
                status,
                trimmedQuery,
                shortAffixes.map(a -> a[0]).orElse(null),
                shortAffixes.map(a -> a[1]).orElse(null),
                PageRequest.of(safePage, ADMIN_PAGE_SIZE + 1));
        boolean hasNext = rows.size() > ADMIN_PAGE_SIZE;
        List<WarrantyRequestSummary> summaries = (hasNext ? rows.subList(0, ADMIN_PAGE_SIZE) : rows).stream()
                .map(WarrantyService::toSummary)
                .toList();
        return new WarrantyAdminPage(summaries, hasNext);
    }

    @Transactional(readOnly = true)
    public WarrantyRequestDetail getForAdmin(UUID actorId, UUID requestId) {
        actors.require(actorId, "ADMIN");
        WarrantyRequestEntity entity = requestRepository.findById(requestId)
                .orElseThrow(OrderException::missing);
        return toDetail(entity);
    }

    public WarrantyRequestDetail transitionForAdmin(UUID actorId, UUID requestId, AdminWarrantyTransitionRequest req) {
        actors.require(actorId, "ADMIN");
        WarrantyRequestEntity entity = requestRepository.findById(requestId)
                .orElseThrow(OrderException::missing);
        if (entity.getVersion() != req.version()) {
            throw OrderException.conflict("VERSION_CONFLICT",
                    "Phiếu bảo hành vừa được cập nhật ở phiên khác. Vui lòng tải lại dữ liệu mới nhất.");
        }

        WarrantyStatus previous = entity.getStatus();
        previous.requireTransition(req.status(), true);

        Instant now = clock.instant();
        entity.setStatus(req.status());
        if (req.serialNumber() != null) {
            entity.setSerialNumber(trimToNull(req.serialNumber(), 100));
        }
        if (req.staffNotes() != null) {
            entity.setStaffNotes(trimToNull(req.staffNotes(), 1000));
        }
        if (req.resolutionNotes() != null) {
            entity.setResolutionNotes(trimToNull(req.resolutionNotes(), 1000));
        }
        entity.setUpdatedAt(now);

        WarrantyRequestEntity saved = requestRepository.saveAndFlush(entity);
        appendEvent(saved.getId(), previous, req.status(), actorId, req.notes().trim(), now);

        if (shouldNotifyCustomer(req.status())) {
            String recipientEmail = resolveCustomerEmail(saved);
            publishNotification(saved, recipientEmail, req.notes().trim());
        }

        return toDetail(saved);
    }

    private List<EligibleWarrantyItem> buildEligibleItemsForOrders(List<Order> orders) {
        if (orders.isEmpty()) return List.of();
        Instant now = clock.instant();
        List<UUID> orderIds = orders.stream().map(Order::id).toList();
        Map<String, List<WarrantyRequestEntity>> requestsByKey = requestRepository.findByOrderIdIn(orderIds).stream()
                .collect(Collectors.groupingBy(r -> r.getOrderId() + ":" + r.getProductId()));

        List<EligibleWarrantyItem> items = new ArrayList<>();
        for (Order order : orders) {
            Instant startAt = resolveWarrantyStartAt(order);
            for (Line line : order.items()) {
                Instant expiresAt = computeWarrantyExpiresAt(startAt, line.warrantyMonths());
                boolean active = line.warrantyMonths() > 0 && !now.isAfter(expiresAt);
                long daysRemaining = active ? Math.max(0, ChronoUnit.DAYS.between(now, expiresAt)) : 0;
                List<WarrantyRequestEntity> productTickets = requestsByKey.getOrDefault(
                        order.id() + ":" + line.productId(), List.of());
                int openQty = sumOpenQuantity(productTickets);
                int remainingQty = Math.max(0, line.quantity() - openQty);

                items.add(new EligibleWarrantyItem(
                        order.id(),
                        order.code(),
                        order.createdAt(),
                        startAt,
                        expiresAt,
                        line.warrantyMonths(),
                        active,
                        daysRemaining,
                        line.productId(),
                        line.name(),
                        line.sku(),
                        line.quantity(),
                        openQty,
                        remainingQty
                ));
            }
        }
        return items;
    }

    private static boolean isOrderEligibleForWarranty(Order order) {
        return order.status() == OrderStatus.DELIVERED || order.status() == OrderStatus.COMPLETED;
    }

    static Instant resolveWarrantyStartAt(Order order) {
        if (order.deliveredAt() != null) {
            return order.deliveredAt();
        }
        if (order.history() != null) {
            Optional<Instant> delivered = order.history().stream()
                    .filter(h -> OrderStatus.DELIVERED.name().equalsIgnoreCase(h.toStatus()))
                    .map(History::createdAt)
                    .min(Comparator.naturalOrder());
            if (delivered.isPresent()) return delivered.get();

            Optional<Instant> completed = order.history().stream()
                    .filter(h -> OrderStatus.COMPLETED.name().equalsIgnoreCase(h.toStatus()))
                    .map(History::createdAt)
                    .min(Comparator.naturalOrder());
            if (completed.isPresent()) return completed.get();
        }
        return order.createdAt();
    }

    static Instant computeWarrantyExpiresAt(Instant startAt, int warrantyMonths) {
        return ZonedDateTime.ofInstant(startAt, VIETNAM_ZONE)
                .plusMonths(Math.max(0, warrantyMonths))
                .withHour(23)
                .withMinute(59)
                .withSecond(59)
                .withNano(0)
                .toInstant();
    }

    private static int sumOpenQuantity(List<WarrantyRequestEntity> list) {
        return list.stream()
                .filter(item -> item.getStatus().isOpenForQuantity())
                .mapToInt(WarrantyRequestEntity::getQuantity)
                .sum();
    }

    private void appendEvent(UUID warrantyRequestId, WarrantyStatus from, WarrantyStatus to,
                             UUID actorId, String notes, Instant createdAt) {
        WarrantyEventEntity event = new WarrantyEventEntity();
        event.setWarrantyRequestId(warrantyRequestId);
        event.setFromStatus(from == null ? null : from.name());
        event.setToStatus(to.name());
        event.setActorId(actorId);
        event.setNotes(notes);
        event.setCreatedAt(createdAt);
        eventRepository.save(event);
    }

    private WarrantyRequestDetail toDetail(WarrantyRequestEntity entity) {
        List<String> images = imageRepository.findByWarrantyRequestIdOrderByCreatedAtAsc(entity.getId()).stream()
                .map(WarrantyImageEntity::getImageUrl)
                .toList();
        List<WarrantyEventView> timeline = eventRepository.findByWarrantyRequestIdOrderByIdAsc(entity.getId()).stream()
                .map(ev -> new WarrantyEventView(
                        ev.getFromStatus(),
                        ev.getToStatus(),
                        labelForStatusName(ev.getToStatus()),
                        ev.getActorId(),
                        ev.getNotes(),
                        ev.getCreatedAt()
                ))
                .toList();
        return new WarrantyRequestDetail(
                entity.getId(),
                entity.getRequestCode(),
                entity.getOrderId(),
                entity.getOrderCodeSnapshot(),
                entity.getProductId(),
                entity.getProductNameSnapshot(),
                entity.getProductSkuSnapshot(),
                entity.getCustomerId(),
                entity.getQuantity(),
                entity.getSerialNumber(),
                entity.getWarrantyMonthsSnapshot(),
                entity.getWarrantyExpiresAt(),
                entity.getIssueType(),
                entity.getIssueType().labelVi(),
                entity.getIssueDescription(),
                entity.getServiceMethod(),
                entity.getServiceMethod().labelVi(),
                entity.getContactName(),
                entity.getContactPhone(),
                entity.getReturnAddress(),
                entity.getStatus(),
                entity.getStatus().labelVi(),
                entity.getStaffNotes(),
                entity.getResolutionNotes(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                images,
                timeline
        );
    }

    private static WarrantyRequestSummary toSummary(WarrantyRequestEntity entity) {
        return new WarrantyRequestSummary(
                entity.getId(),
                entity.getRequestCode(),
                entity.getOrderId(),
                entity.getOrderCodeSnapshot(),
                entity.getProductId(),
                entity.getProductNameSnapshot(),
                entity.getProductSkuSnapshot(),
                entity.getCustomerId(),
                entity.getQuantity(),
                entity.getSerialNumber(),
                entity.getWarrantyMonthsSnapshot(),
                entity.getWarrantyExpiresAt(),
                entity.getIssueType(),
                entity.getIssueType().labelVi(),
                entity.getServiceMethod(),
                entity.getServiceMethod().labelVi(),
                entity.getStatus(),
                entity.getStatus().labelVi(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private void publishNotification(WarrantyRequestEntity saved, String email, String notes) {
        if (events == null || email == null || email.isBlank()) return;
        events.publishEvent(new WarrantyNotification(
                saved.getId(),
                saved.getRequestCode(),
                email,
                saved.getContactName(),
                saved.getOrderCodeSnapshot(),
                saved.getProductNameSnapshot(),
                saved.getQuantity(),
                saved.getServiceMethod(),
                saved.getStatus(),
                notes,
                saved.getResolutionNotes(),
                saved.getWarrantyExpiresAt()
        ));
    }

    private String resolveCustomerEmail(WarrantyRequestEntity entity) {
        try {
            Order order = orderRepository.get(entity.getOrderId(), false);
            if (order.email() != null && !order.email().isBlank()) {
                return order.email();
            }
        } catch (Exception ignored) { /* fallback to user lookup */ }
        return userRepository.findById(entity.getCustomerId()).map(User::getEmail).orElse(null);
    }

    private static boolean shouldNotifyCustomer(WarrantyStatus status) {
        return status == WarrantyStatus.APPROVED
                || status == WarrantyStatus.RESOLVED
                || status == WarrantyStatus.COMPLETED
                || status == WarrantyStatus.REJECTED;
    }

    private static List<String> sanitizeImageUrls(List<String> rawUrls) {
        if (rawUrls == null || rawUrls.isEmpty()) return List.of();
        List<String> cleaned = new ArrayList<>();
        for (String url : rawUrls) {
            if (url == null || url.isBlank()) continue;
            String trimmed = url.trim();
            if (!(trimmed.startsWith("/api/warranties/images/")
                    || trimmed.startsWith("https://")
                    || trimmed.startsWith("http://"))) {
                throw OrderException.badRequest("WARRANTY_IMAGE_URL_INVALID",
                        "Đường dẫn ảnh minh họa phải là ảnh tải lên hệ thống hoặc URL http(s) hợp lệ.");
            }
            if (cleaned.size() < 5 && !cleaned.contains(trimmed)) {
                cleaned.add(trimmed);
            }
        }
        return cleaned;
    }

    private static String generateRequestCode() {
        return "BH-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static String trimToNull(String value, int maxLen) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private static String labelForStatusName(String statusName) {
        try {
            return WarrantyStatus.valueOf(statusName).labelVi();
        } catch (Exception ex) {
            return statusName;
        }
    }
}
