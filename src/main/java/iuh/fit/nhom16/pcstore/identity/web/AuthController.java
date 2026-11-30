package iuh.fit.nhom16.pcstore.identity.web;

import iuh.fit.nhom16.pcstore.cart.security.CartOwnerResolver;
import iuh.fit.nhom16.pcstore.cart.service.CartStorageService;
import iuh.fit.nhom16.pcstore.identity.application.AuthService;
import iuh.fit.nhom16.pcstore.identity.domain.User;
import iuh.fit.nhom16.pcstore.identity.infrastructure.UserRepository;
import iuh.fit.nhom16.pcstore.identity.model.AuthenticatedAccount;
import iuh.fit.nhom16.pcstore.identity.web.dto.ForgotPasswordRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.LoginRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.RegisterRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.RegisterSendOtpRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.RegisterWithOtpRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.ResetPasswordRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.UserDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.WebUtils;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/auth")
@ConditionalOnProperty(name = "app.test-login.enabled", havingValue = "false", matchIfMissing = true)
public class AuthController {

    private final AuthService authService;
    private final CartStorageService carts;

    public AuthController(AuthService authService, UserRepository userRepository, CartStorageService carts) {
        this.authService = authService;
        this.carts = carts;
    }

    @PostMapping("/register")
    public ResponseEntity<UserDto> register(@Valid @RequestBody RegisterRequest req) {
        UserDto created = authService.register(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/register/send-otp")
    public ResponseEntity<Map<String, String>> sendRegistrationOtp(@Valid @RequestBody RegisterSendOtpRequest req) {
        authService.sendRegistrationEmailOtp(req);
        return ResponseEntity.ok(Map.of(
                "message", "Mã OTP 6 chữ số đã được gửi tới email của bạn. Vui lòng kiểm tra hộp thư để hoàn tất đăng ký."
        ));
    }

    @PostMapping("/register/confirm")
    public ResponseEntity<UserDto> confirmRegistration(@Valid @RequestBody RegisterWithOtpRequest req) {
        UserDto created = authService.registerWithEmailOtp(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/login")
    public ResponseEntity<UserDto> login(@Valid @RequestBody LoginRequest req, HttpServletRequest request) {
        User user = authService.authenticate(req.username(), req.password());

        Set<SimpleGrantedAuthority> authorities = toAuthorities(user.getRoles());

        HttpSession session = request.getSession(true);
        synchronized (WebUtils.getSessionMutex(session)) {
            // Merge must commit before the session is authenticated or a success response is published.
            var cart = carts.merge(session, user.getId());
            request.changeSessionId();
            session.removeAttribute(CartOwnerResolver.DEMO_OWNER);
            var identity = new AuthenticatedAccount(user.getId(), user.getEmail(), user.getSessionVersion());
            var authentication = UsernamePasswordAuthenticationToken.authenticated(identity, null, authorities);
            SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
            securityContext.setAuthentication(authentication);
            SecurityContextHolder.setContext(securityContext);
            session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);
            return ResponseEntity.ok(UserDto.fromEntity(user).withCart(cart));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ResponseEntity.ok(Map.of("message", "Đăng xuất thành công"));
    }

    @GetMapping("/me")
    public ResponseEntity<UserDto> getCurrentUser(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        try {
            User user = authService.requireAuthenticatedUser(auth);
            return ResponseEntity.ok(UserDto.fromEntity(user));
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.UNAUTHORIZED || ex.getStatusCode() == HttpStatus.FORBIDDEN) {
                SecurityContextHolder.clearContext();
                HttpSession session = request != null ? request.getSession(false) : null;
                // A guest also has a session, used for the cart. Only expire a
                // session here when it carried an account that is no longer valid.
                if (session != null && auth != null && !(auth instanceof AnonymousAuthenticationToken)) {
                    session.invalidate();
                }
            }
            throw ex;
        }
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest req) {
        authService.initiateForgotPassword(req.email());
        return ResponseEntity.ok(Map.of(
                "message", "Nếu email tồn tại trong hệ thống, mã xác thực OTP đã được gửi đến hòm thư của bạn."
        ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        authService.resetPasswordWithOtp(req);
        return ResponseEntity.ok(Map.of("message", "Đặt lại mật khẩu thành công. Vui lòng đăng nhập với mật khẩu mới."));
    }

    public static Set<SimpleGrantedAuthority> toAuthorities(Set<String> roles) {
        if (roles == null) return Set.of();
        return roles.stream()
                .filter(role -> role != null && !role.isBlank())
                .map(String::trim)
                .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toSet());
    }
}
