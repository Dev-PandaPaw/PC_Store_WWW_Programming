package iuh.fit.nhom16.pcstore.aftersales.web;

import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyImageStorage;
import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyImageStorage.StoredImage;
import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyService;
import iuh.fit.nhom16.pcstore.aftersales.web.dto.WarrantyDtos.*;
import iuh.fit.nhom16.pcstore.sales.security.OrderActorResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/warranties")
public class WarrantyController {

    private final WarrantyService warrantyService;
    private final WarrantyImageStorage imageStorage;
    private final OrderActorResolver actors;

    public WarrantyController(
            WarrantyService warrantyService,
            WarrantyImageStorage imageStorage,
            OrderActorResolver actors
    ) {
        this.warrantyService = warrantyService;
        this.imageStorage = imageStorage;
        this.actors = actors;
    }

    @GetMapping("/eligible-items")
    public List<EligibleWarrantyItem> eligibleItems(Authentication auth, HttpServletRequest request) {
        return warrantyService.listEligibleItems(actors.resolve(auth, request.getSession()));
    }

    @GetMapping("/lookup")
    public WarrantyLookupResult lookup(
            Authentication auth,
            HttpServletRequest request,
            @RequestParam("code") String code
    ) {
        return warrantyService.lookup(actors.resolve(auth, request.getSession()), code);
    }

    @GetMapping("/requests")
    public List<WarrantyRequestSummary> listMyRequests(Authentication auth, HttpServletRequest request) {
        return warrantyService.listMyRequests(actors.resolve(auth, request.getSession()));
    }

    @GetMapping("/requests/{id}")
    public WarrantyRequestDetail getMyRequest(
            Authentication auth,
            HttpServletRequest request,
            @PathVariable UUID id
    ) {
        return warrantyService.getMyRequest(actors.resolve(auth, request.getSession()), id);
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public WarrantyRequestDetail createRequest(
            Authentication auth,
            HttpServletRequest request,
            @Valid @RequestBody CreateWarrantyRequest body
    ) {
        return warrantyService.createRequest(actors.resolve(auth, request.getSession()), body);
    }

    @PostMapping("/requests/{id}/cancel")
    public WarrantyRequestDetail cancelRequest(
            Authentication auth,
            HttpServletRequest request,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) CancelWarrantyRequest body
    ) {
        return warrantyService.cancelRequest(actors.resolve(auth, request.getSession()), id, body);
    }

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, String>> uploadImage(
            Authentication auth,
            HttpServletRequest request,
            @RequestParam("file") MultipartFile file
    ) {
        warrantyService.verifyCustomer(actors.resolve(auth, request.getSession()));
        String url = imageStorage.store(file);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("url", url));
    }

    @GetMapping("/images/{filename}")
    public ResponseEntity<byte[]> readImage(@PathVariable String filename) {
        StoredImage stored = imageStorage.load(filename);
        return ResponseEntity.ok()
                .contentType(stored.mediaType())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .body(stored.bytes());
    }
}
