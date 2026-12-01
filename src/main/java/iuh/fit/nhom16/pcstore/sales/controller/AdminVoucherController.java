package iuh.fit.nhom16.pcstore.sales.controller;

import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.CreateRequest;
import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.UpdateRequest;
import iuh.fit.nhom16.pcstore.sales.repository.OrderRepository.Voucher;
import iuh.fit.nhom16.pcstore.sales.security.OrderActorResolver;
import iuh.fit.nhom16.pcstore.sales.service.VoucherAdminService;
import iuh.fit.nhom16.pcstore.sales.service.VoucherAdminService.VoucherPage;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/vouchers")
public class AdminVoucherController {
    private final VoucherAdminService service;
    private final OrderActorResolver actors;

    public AdminVoucherController(VoucherAdminService service, OrderActorResolver actors) {
        this.service = service;
        this.actors = actors;
    }

    @GetMapping
    public VoucherPage list(Authentication auth, HttpServletRequest request,
                            @RequestParam(defaultValue = "") String query,
                            @RequestParam(defaultValue = "0") int page) {
        return service.list(actors.resolve(auth, request.getSession()), query, page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Voucher create(Authentication auth, HttpServletRequest request, @Valid @RequestBody CreateRequest body) {
        return service.create(actors.resolve(auth, request.getSession()), body);
    }

    @PatchMapping("/{code}")
    public Voucher update(Authentication auth, HttpServletRequest request, @PathVariable String code,
                          @Valid @RequestBody UpdateRequest body) {
        return service.update(actors.resolve(auth, request.getSession()), code, body);
    }
}
