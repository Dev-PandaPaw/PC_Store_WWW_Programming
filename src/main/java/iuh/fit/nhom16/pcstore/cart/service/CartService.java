package iuh.fit.nhom16.pcstore.cart.service;

import iuh.fit.nhom16.pcstore.cart.exception.CartException;
import iuh.fit.nhom16.pcstore.cart.model.CartSession;
import iuh.fit.nhom16.pcstore.catalog.api.dto.CartProductSnapshot;
import iuh.fit.nhom16.pcstore.catalog.infrastructure.persistence.ProductRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static iuh.fit.nhom16.pcstore.cart.dto.CartDtos.*;


// xu ly logic nghiep vu gio hang
@Service
public class CartService {
    public static final int MAX_DISTINCT_SKUS = 20;
    public static final int MAX_QUANTITY_PER_SKU = 99;

    private final ProductRepository productRepository;

    public CartService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public CartResponse get(CartSession cart) {
        synchronized (cart) {
            return response(cart);
        }
    }

    public CartResponse add(CartSession cart, AddItemRequest request) {
        synchronized (cart) {
            requirePositive(request.quantity());
            if (request.operationId() != null) {
                CartSession.AppliedAddOperation previous = cart.appliedAdd(request.operationId());
                if (previous != null) {
                    if (!previous.productId().equals(request.productId()) || previous.quantity() != request.quantity()) {
                        throw conflict("CART_IDEMPOTENCY_CONFLICT", "Mã thao tác thêm giỏ hàng đã được sử dụng cho yêu cầu khác.");
                    }
                    return response(cart);
                }
            }
            requireVersion(cart, request.cartVersion());
            var ids = new LinkedHashSet<>(cart.componentQuantities().keySet());
            ids.add(request.productId());
            var products = lockedProducts(ids);
            addLine(cart, request, products);
            if (request.operationId() != null) {
                cart.recordAppliedAdd(new CartSession.AppliedAddOperation(request.operationId(), request.productId(), request.quantity()));
            }
            return response(cart, products);
        }
    }

    // Merge validates each line under product FOR SHARE locks and builds the response once.
    public CartResponse merge(CartSession cart, CartSession guest) {
        synchronized (cart) {
            var ids = new LinkedHashSet<>(cart.componentQuantities().keySet());
            ids.addAll(guest.componentQuantities().keySet());
            var products = lockedProducts(ids);
            guest.quantities().forEach((id, quantity) -> addLine(cart, new AddItemRequest(id, quantity, cart.version()), products));
            guest.packs().forEach((id, parts) -> putPack(cart, id, parts, products));
            guest.appliedAdds().values().forEach(cart::recordAppliedAdd);
            return response(cart, products);
        }
    }

    private void addLine(CartSession cart, AddItemRequest request, Map<UUID, CartProductSnapshot> products) {
        requirePositive(request.quantity());
        requireVersion(cart, request.cartVersion());
        CartProductSnapshot product = product(products, request.productId());
        requireForPurchase(product);

        var totals = cart.componentQuantities();
        if (!totals.containsKey(product.id()) && totals.size() >= MAX_DISTINCT_SKUS) {
            throw conflict("CART_ITEM_LIMIT", "Giỏ hàng chỉ hỗ trợ tối đa 20 SKU khác nhau.");
        }
        int existingQty = totals.getOrDefault(product.id(), 0);
        requireQuantityWithinLimits(product, existingQty, existingQty + request.quantity(), true);
        cart.quantities().merge(product.id(), request.quantity(), Integer::sum);
        cart.incrementVersion();
    }

    public CartResponse update(CartSession cart, UUID productId, UpdateItemRequest request) {
        synchronized (cart) {
            requirePositive(request.quantity());
            requireVersion(cart, request.cartVersion());
            if (!cart.quantities().containsKey(productId)) {
                throw new CartException(HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "Sản phẩm không có trong giỏ hàng.");
            }
            var totals = cart.componentQuantities();
            var products = lockedProducts(totals.keySet());
            CartProductSnapshot product = product(products, productId);
            requireForPurchase(product);
            int existingQty = cart.quantities().get(productId);
            int packed = totals.get(productId) - existingQty;
            requireQuantityWithinLimits(product, totals.get(productId), packed + request.quantity(), false);
            if (existingQty == request.quantity()) {
                return response(cart, products);
            }
            cart.quantities().put(productId, request.quantity());
            cart.incrementVersion();
            return response(cart, products);
        }
    }

    public CartResponse remove(CartSession cart, UUID productId, long cartVersion) {
        synchronized (cart) {
            requireVersion(cart, cartVersion);
            if (cart.quantities().remove(productId) == null) {
                throw new CartException(HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "Sản phẩm không có trong giỏ hàng.");
            }
            cart.incrementVersion();
            return response(cart);
        }
    }

    public CartResponse clear(CartSession cart, long cartVersion) {
        synchronized (cart) {
            requireVersion(cart, cartVersion);
            if (!cart.quantities().isEmpty() || !cart.packs().isEmpty()) {
                cart.quantities().clear();
                cart.packs().clear();
                cart.incrementVersion();
            }
            return response(cart);
        }
    }

    public CartResponse addPack(CartSession cart, AddPackRequest request) {
        synchronized (cart) {
            var existing = cart.packs().get(request.packId());
            if (existing != null) {
                requireSamePack(existing, request.productIds());
                return response(cart);
            }
            requireVersion(cart, request.cartVersion());
            var ids = new LinkedHashSet<>(cart.componentQuantities().keySet());
            ids.addAll(request.productIds());
            var products = lockedProducts(ids);
            putPack(cart, request.packId(), request.productIds(), products);
            return response(cart, products);
        }
    }

    private void putPack(CartSession cart, UUID packId, List<UUID> partIds, Map<UUID, CartProductSnapshot> products) {
        if (cart.packs().containsKey(packId)) {
            requireSamePack(cart.packs().get(packId), partIds);
            return;
        }
        if (partIds.size() < 2 || partIds.size() > 9 || new LinkedHashSet<>(partIds).size() != partIds.size()) {
            throw new CartException(HttpStatus.BAD_REQUEST, "CART_INVALID_PACK", "Danh sách linh kiện của bộ PC không hợp lệ.");
        }
        var totals = cart.componentQuantities();
        var allIds = new LinkedHashSet<>(totals.keySet());
        allIds.addAll(partIds);
        if (cart.packs().size() >= MAX_DISTINCT_SKUS || allIds.size() > MAX_DISTINCT_SKUS) {
            throw conflict("CART_ITEM_LIMIT", "Giỏ hàng chỉ hỗ trợ tối đa 20 bộ PC và 20 SKU khác nhau.");
        }
        for (UUID id : partIds) {
            var part = product(products, id);
            requireForPurchase(part);
            if (part.price().signum() <= 0) {
                throw conflict("CART_PRODUCT_UNAVAILABLE", part.name() + " chưa có giá bán.");
            }
            int existing = totals.getOrDefault(id, 0);
            requireQuantityWithinLimits(part, existing, existing + 1, true);
        }
        cart.packs().put(packId, List.copyOf(partIds));
        cart.incrementVersion();
    }

    private void requireSamePack(List<UUID> previous, List<UUID> requested) {
        if (!previous.equals(requested)) {
            throw conflict("CART_IDEMPOTENCY_CONFLICT", "Mã bộ PC đã được dùng cho cấu hình khác.");
        }
    }

    public CartResponse removePack(CartSession cart, UUID packId, long cartVersion) {
        synchronized (cart) {
            requireVersion(cart, cartVersion);
            if (cart.packs().remove(packId) == null) {
                throw new CartException(HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "Bộ PC không còn trong giỏ hàng.");
            }
            cart.incrementVersion();
            return response(cart);
        }
    }

    private Map<UUID, CartProductSnapshot> products(Collection<UUID> ids) {
        return ids.isEmpty() ? Map.of() : productRepository.findCartProducts(ids).stream().collect(Collectors.toMap(CartProductSnapshot::id, product -> product));
    }

    private Map<UUID, CartProductSnapshot> lockedProducts(Collection<UUID> ids) {
        return ids.isEmpty() ? Map.of() : productRepository.lockCartProducts(ids).stream().collect(Collectors.toMap(CartProductSnapshot::id, product -> product));
    }

    private CartProductSnapshot product(Map<UUID, CartProductSnapshot> products, UUID id) {
        CartProductSnapshot product = products.get(id);
        if (product == null) {
            throw new CartException(HttpStatus.NOT_FOUND, "CART_PRODUCT_NOT_FOUND", "Sản phẩm không tồn tại.");
        }
        return product;
    }

    private void requireVersion(CartSession cart, long expected) {
        if (cart.version() != expected) {
            throw conflict("CART_VERSION_CONFLICT", "Giỏ hàng đã thay đổi ở phiên khác. Vui lòng tải lại giỏ hàng.");
        }
    }

    private void requireForPurchase(CartProductSnapshot product) {
        if (!"ACTIVE".equalsIgnoreCase(product.status())) {
            throw conflict("CART_PRODUCT_UNAVAILABLE", "Sản phẩm hiện không còn được bán.");
        }
    }

    private void requirePositive(Integer quantity) {
        if (quantity == null || quantity < 1 || quantity > 99) {
            throw new CartException(HttpStatus.BAD_REQUEST, "CART_INVALID_QUANTITY", "Số lượng phải là số nguyên từ 1 đến 99.");
        }
    }

    private void requireQuantityWithinLimits(CartProductSnapshot product, int existingQuantity, int targetQuantity, boolean adding) {
        int available = available(product);
        int maxAllowed = Math.min(MAX_QUANTITY_PER_SKU, available);
        int remainingAddable = Math.max(0, maxAllowed - existingQuantity);

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("availableQuantity", available);
        details.put("currentCartQuantity", existingQuantity);
        details.put("remainingAddableQuantity", remainingAddable);

        if (targetQuantity > available) {
            String message;
            if (available <= 0) {
                message = "Sản phẩm hiện đã hết hàng. Số lượng còn có thể thêm: 0.";
            } else if (remainingAddable == 0) {
                message = "Giỏ hàng đang có " + existingQuantity + "/" + available + " sản phẩm khả dụng, không thể thêm nữa (số lượng còn có thể thêm: 0).";
            } else if (adding && existingQuantity > 0) {
                message = "Số lượng yêu cầu vượt quá tồn khả dụng (" + available + "). Giỏ hàng đang có " + existingQuantity + ", còn có thể thêm tối đa " + remainingAddable + " sản phẩm.";
            } else if (adding) {
                message = "Số lượng yêu cầu vượt quá tồn khả dụng (" + available + "). Còn có thể thêm tối đa " + remainingAddable + " sản phẩm.";
            } else {
                message = "Số lượng yêu cầu vượt quá tồn khả dụng (" + available + "). Giỏ hàng đang có " + existingQuantity + ", còn có thể thêm tối đa " + remainingAddable + " sản phẩm.";
            }
            throw new CartException(HttpStatus.CONFLICT, "CART_INSUFFICIENT_STOCK", message, details);
        }

        if (targetQuantity > MAX_QUANTITY_PER_SKU) {
            int remainingByCap = Math.max(0, MAX_QUANTITY_PER_SKU - existingQuantity);
            details.put("remainingAddableQuantity", remainingByCap);
            throw new CartException(HttpStatus.CONFLICT, "CART_QUANTITY_LIMIT", "Mỗi SKU chỉ được mua tối đa 99 sản phẩm. Giỏ hàng đang có " + existingQuantity + ", còn có thể thêm tối đa " + remainingByCap + " sản phẩm.", details);
        }
    }

    private int available(CartProductSnapshot product) {
        return Math.max(0, product.stockOnHand() - product.reservedQuantity());
    }

    private CartException conflict(String code, String message) {
        return new CartException(HttpStatus.CONFLICT, code, message);
    }

    private CartResponse response(CartSession cart) {
        return response(cart, products(cart.componentQuantities().keySet()));
    }

    private CartResponse response(CartSession cart, Map<UUID, CartProductSnapshot> products) {
        List<CartItemResponse> items = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : cart.quantities().entrySet()) {
            items.add(responseItem(entry.getKey(), entry.getValue(), products));
        }
        List<CartPackResponse> packs = cart.packs().entrySet().stream().map(entry -> {
            List<CartItemResponse> parts = entry.getValue().stream().map(id -> responseItem(id, 1, products)).toList();
            return new CartPackResponse(entry.getKey(), "Custom PC", parts, subtotal(parts),
                    parts.stream().allMatch(part -> part.purchasable() && part.unitPrice().signum() > 0));
        }).toList();
        int totalQuantity = items.stream().mapToInt(CartItemResponse::quantity).sum() + packs.size();
        BigDecimal total = subtotal(items).add(packs.stream().map(CartPackResponse::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        return new CartResponse(cart.version(), List.copyOf(items), totalQuantity, total, packs);
    }

    private CartItemResponse responseItem(UUID id, int quantity, Map<UUID, CartProductSnapshot> products) {
        var product = products.get(id);
        if (product == null) {
            return new CartItemResponse(id, null, "Sản phẩm không còn tồn tại", BigDecimal.ZERO, quantity, 0, false);
        }
        int available = available(product);
        boolean purchasable = "ACTIVE".equalsIgnoreCase(product.status()) && quantity <= available;
        return new CartItemResponse(id, product.sku(), product.name(), product.price(), quantity, available, purchasable);
    }

    private BigDecimal subtotal(List<CartItemResponse> items) {
        return items.stream().map(item -> item.unitPrice().multiply(BigDecimal.valueOf(item.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
