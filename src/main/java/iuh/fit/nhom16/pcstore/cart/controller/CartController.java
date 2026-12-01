package iuh.fit.nhom16.pcstore.cart.controller;

import iuh.fit.nhom16.pcstore.cart.exception.CartException;
import iuh.fit.nhom16.pcstore.cart.security.CartOwnerResolver;
import iuh.fit.nhom16.pcstore.cart.service.CartService;
import iuh.fit.nhom16.pcstore.cart.service.CartStorageService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

import static iuh.fit.nhom16.pcstore.cart.dto.CartDtos.*;

@RestController
@Validated
@RequestMapping("/api/v1/cart")
public class CartController {
    private final CartService cartService;
    private final CartStorageService storage;
    private final CartOwnerResolver owners;

    public CartController(CartService cartService, CartStorageService storage, CartOwnerResolver owners) {
        this.cartService = cartService;
        this.storage = storage;
        this.owners = owners;
    }

    // lay toan bo thong tin gio hang cua nguoi dung hien tai
    @GetMapping
    public CartResponse getCart(HttpSession session, Authentication authentication) {
        return storage.get(session, owners.resolve(authentication, session));
    }


    // them san pham vao gio hang
    // idemptency la lay thong tin tren header - ID thao tac them san pham
    // body - gom FTO addItemRequest
    @PostMapping("/items")
    public CartResponse addItem(HttpSession session,
                                Authentication authentication,
                                @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyHeader,
                                @Valid @RequestBody AddItemRequest request) {
        AddItemRequest resolved = resolveAddOperationId(request, idempotencyHeader);
        return storage.executeAdd(session, owners.resolve(authentication, session), resolved);
    }


    // cap nhat so luong san pham trong gio hang
    @PatchMapping("/items/{productId}")
    public CartResponse updateItem(HttpSession session,
                                   Authentication authentication,
                                   @PathVariable UUID productId,
                                   @Valid @RequestBody UpdateItemRequest request) {
        return storage.executeChecked(session, owners.resolve(authentication, session),
                cart -> cartService.update(cart, productId, request));
    }


    // xoa san pham ra khoi gio hang
    @DeleteMapping("/items/{productId}")
    public CartResponse removeItem(HttpSession session,
                                   Authentication authentication,
                                   @PathVariable UUID productId,
                                   @RequestParam @NotNull @Min(0) Long cartVersion) {
        return storage.execute(session, owners.resolve(authentication, session),
                cart -> cartService.remove(cart, productId, cartVersion));
    }


    @PostMapping("/packs")
    public CartResponse addPack(HttpSession session, Authentication authentication,
                                @Valid @RequestBody AddPackRequest request) {
        return storage.executeChecked(session, owners.resolve(authentication, session),
                cart -> cartService.addPack(cart, request));
    }

    @DeleteMapping("/packs/{packId}")
    public CartResponse removePack(HttpSession session, Authentication authentication, @PathVariable UUID packId,
                                   @RequestParam @NotNull @Min(0) Long cartVersion) {
        return storage.execute(session, owners.resolve(authentication, session),
                cart -> cartService.removePack(cart, packId, cartVersion));
    }

    // delete all cart
    @DeleteMapping
    public CartResponse clearCart(HttpSession session,
                                  Authentication authentication,
                                  @RequestParam @NotNull @Min(0) Long cartVersion) {
        return storage.execute(session, owners.resolve(authentication, session),
                cart -> cartService.clear(cart, cartVersion));
    }


    // gop san pham
    // vi du: user truy cap website voi role guest
    // khi dang nhap thi gop gio hien tai vao gio cua khach hang co tu truoc
    @PostMapping("/merge")
    public CartResponse merge(HttpSession session,
                              Authentication authentication) {
        return storage.merge(session, owners.resolve(authentication, session));
    }

    // kiem tra operationId o header request
    private AddItemRequest resolveAddOperationId(AddItemRequest request, String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return request;
        }
        UUID headerUuid;
        try {
            headerUuid = UUID.fromString(headerValue.trim());
        } catch (IllegalArgumentException ex) {
            throw new CartException(HttpStatus.BAD_REQUEST, "CART_INVALID_OPERATION_ID",
                    "Idempotency-Key phải là UUID hợp lệ.");
        }
        if (request.operationId() != null && !request.operationId().equals(headerUuid)) {
            throw new CartException(HttpStatus.BAD_REQUEST, "CART_INVALID_OPERATION_ID",
                    "Idempotency-Key không khớp với operationId trong dữ liệu gửi lên.");
        }
        return request.withOperationId(headerUuid);
    }
}
