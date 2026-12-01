package iuh.fit.nhom16.pcstore.aftersales.web;

import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyService;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyStatus;
import iuh.fit.nhom16.pcstore.aftersales.web.dto.WarrantyDtos.*;
import iuh.fit.nhom16.pcstore.sales.security.OrderActorResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/warranties")
public class AdminWarrantyController {

    private final WarrantyService warrantyService;
    private final OrderActorResolver actors;

    public AdminWarrantyController(WarrantyService warrantyService, OrderActorResolver actors) {
        this.warrantyService = warrantyService;
        this.actors = actors;
    }

    @GetMapping
    public WarrantyAdminPage list(
            Authentication auth,
            HttpServletRequest request,
            @RequestParam(defaultValue = "") String query,
            @RequestParam(required = false) WarrantyStatus status,
            @RequestParam(defaultValue = "0") int page
    ) {
        return warrantyService.listForAdmin(actors.resolve(auth, request.getSession()), query, status, page);
    }

    @GetMapping("/{id}")
    public WarrantyRequestDetail get(
            Authentication auth,
            HttpServletRequest request,
            @PathVariable UUID id
    ) {
        return warrantyService.getForAdmin(actors.resolve(auth, request.getSession()), id);
    }

    @PatchMapping("/{id}/status")
    public WarrantyRequestDetail transition(
            Authentication auth,
            HttpServletRequest request,
            @PathVariable UUID id,
            @Valid @RequestBody AdminWarrantyTransitionRequest body
    ) {
        return warrantyService.transitionForAdmin(actors.resolve(auth, request.getSession()), id, body);
    }
}
