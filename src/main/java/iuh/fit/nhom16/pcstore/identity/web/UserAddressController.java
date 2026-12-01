package iuh.fit.nhom16.pcstore.identity.web;

import iuh.fit.nhom16.pcstore.identity.application.AuthService;
import iuh.fit.nhom16.pcstore.identity.application.UserAddressService;
import iuh.fit.nhom16.pcstore.identity.domain.User;
import iuh.fit.nhom16.pcstore.identity.web.dto.UserAddressDto;
import iuh.fit.nhom16.pcstore.identity.web.dto.UserAddressRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/account/addresses")
public class UserAddressController {

    private final AuthService authService;
    private final UserAddressService userAddressService;

    public UserAddressController(AuthService authService, UserAddressService userAddressService) {
        this.authService = authService;
        this.userAddressService = userAddressService;
    }

    @GetMapping
    public ResponseEntity<List<UserAddressDto>> list(Authentication authentication) {
        User user = authService.requireAuthenticatedUser(authentication);
        return ResponseEntity.ok(userAddressService.list(user.getId()));
    }

    @PostMapping
    public ResponseEntity<UserAddressDto> create(
            @Valid @RequestBody UserAddressRequest req,
            Authentication authentication
    ) {
        User user = authService.requireAuthenticatedUser(authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userAddressService.create(user.getId(), req));
    }

    @PutMapping("/{addressId}")
    public ResponseEntity<UserAddressDto> update(
            @PathVariable UUID addressId,
            @Valid @RequestBody UserAddressRequest req,
            Authentication authentication
    ) {
        User user = authService.requireAuthenticatedUser(authentication);
        return ResponseEntity.ok(userAddressService.update(user.getId(), addressId, req));
    }

    @PatchMapping("/{addressId}/default")
    public ResponseEntity<UserAddressDto> setDefault(
            @PathVariable UUID addressId,
            Authentication authentication
    ) {
        User user = authService.requireAuthenticatedUser(authentication);
        return ResponseEntity.ok(userAddressService.setDefault(user.getId(), addressId));
    }

    @DeleteMapping("/{addressId}")
    public ResponseEntity<Void> delete(
            @PathVariable UUID addressId,
            Authentication authentication
    ) {
        User user = authService.requireAuthenticatedUser(authentication);
        userAddressService.delete(user.getId(), addressId);
        return ResponseEntity.noContent().build();
    }
}
