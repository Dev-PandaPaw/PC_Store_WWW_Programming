package iuh.fit.nhom16.pcstore.identity.web;

import iuh.fit.nhom16.pcstore.identity.application.AuthService;
import iuh.fit.nhom16.pcstore.identity.domain.User;
import iuh.fit.nhom16.pcstore.identity.web.dto.ChangePasswordRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.ChangePasswordSendOtpRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.UpdateProfileRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.UserDto;
import iuh.fit.nhom16.pcstore.identity.web.dto.VerifyEmailOtpRequest;
import iuh.fit.nhom16.pcstore.identity.web.dto.VerifyPhoneOtpRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final AuthService authService;

    public AccountController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/profile")
    public ResponseEntity<UserDto> getProfile(Authentication authentication) {
        User user = authService.requireAuthenticatedUser(authentication);
        return ResponseEntity.ok(UserDto.fromEntity(user));
    }

    @PutMapping("/profile")
    public ResponseEntity<UserDto> updateProfile(@Valid @RequestBody UpdateProfileRequest req,
                                                 Authentication authentication) {
        User user = authService.requireAuthenticatedUser(authentication);
        UserDto updated = authService.updateProfile(user.getId(), req);
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/change-password/send-otp")
    public ResponseEntity<Map<String, String>> sendChangePasswordOtp(
            @Valid @RequestBody ChangePasswordSendOtpRequest req,
            Authentication authentication) {
        User current = authService.requireAuthenticatedUser(authentication);
        authService.sendChangePasswordOtp(current.getId(), req);
        return ResponseEntity.ok(Map.of(
                "message", "Mã OTP 6 chữ số đã được gửi tới email tài khoản của bạn để xác nhận đổi mật khẩu."
        ));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Map<String, String>> changePassword(@Valid @RequestBody ChangePasswordRequest req,
                                                              Authentication authentication,
                                                              HttpServletRequest request) {
        User current = authService.requireAuthenticatedUser(authentication);
        authService.changePassword(current.getId(), req);

        // Kết thúc cả phiên đăng nhập hiện tại và vô hiệu mọi phiên khác qua sessionVersion
        SecurityContextHolder.clearContext();
        HttpSession session = request != null ? request.getSession(false) : null;
        if (session != null) {
            session.invalidate();
        }

        return ResponseEntity.ok(Map.of(
                "message", "Đổi mật khẩu thành công. Phiên đăng nhập đã kết thúc, vui lòng đăng nhập lại."
        ));
    }

    @PostMapping("/email/send-otp")
    public ResponseEntity<Map<String, String>> sendEmailOtp(Authentication authentication) {
        User user = authService.requireAuthenticatedUser(authentication);
        authService.sendEmailVerificationOtp(user.getId());
        return ResponseEntity.ok(Map.of(
                "message", "Mã OTP 6 chữ số đã được gửi tới email tài khoản của bạn."
        ));
    }

    @PostMapping("/email/verify-otp")
    public ResponseEntity<UserDto> verifyEmailOtp(@Valid @RequestBody VerifyEmailOtpRequest req,
                                                  Authentication authentication) {
        User user = authService.requireAuthenticatedUser(authentication);
        UserDto updated = authService.verifyEmailWithOtp(user.getId(), req.otpCode());
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/phone/send-otp")
    public ResponseEntity<Map<String, String>> sendPhoneOtp(Authentication authentication) {
        User user = authService.requireAuthenticatedUser(authentication);
        authService.sendPhoneVerificationOtp(user.getId());
        return ResponseEntity.ok(Map.of(
                "message", "Mã OTP 6 chữ số đã được gửi tới email tài khoản của bạn để xác minh số điện thoại."
        ));
    }

    @PostMapping("/phone/verify-otp")
    public ResponseEntity<UserDto> verifyPhoneOtp(@Valid @RequestBody VerifyPhoneOtpRequest req,
                                                  Authentication authentication) {
        User user = authService.requireAuthenticatedUser(authentication);
        UserDto updated = authService.verifyPhoneWithOtp(user.getId(), req.otpCode());
        return ResponseEntity.ok(updated);
    }
}

