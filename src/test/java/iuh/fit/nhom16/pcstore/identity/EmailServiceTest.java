package iuh.fit.nhom16.pcstore.identity;

import iuh.fit.nhom16.pcstore.identity.application.EmailService;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class EmailServiceTest {

    @Test
    void localProfileSkipsSmtpWhenCredentialsAreMissing() {
        var env = new MockEnvironment().withProperty("spring.profiles.active", "local");
        env.setActiveProfiles("local");
        var mailSender = new JavaMailSenderImpl();
        var service = new EmailService(mailSender, env);
        ReflectionTestUtils.setField(service, "fromEmail", "");
        ReflectionTestUtils.setField(service, "mailPassword", "");

        assertDoesNotThrow(() -> service.sendAccountVerificationOtpEmail("user@example.com", "123456"));
    }

    @Test
    void configuredSmtpSendsAccountVerificationOtpAndSurfacesFailure() {
        var env = new MockEnvironment();
        env.setActiveProfiles("local");

        AtomicReference<String> sentSubject = new AtomicReference<>();
        JavaMailSenderImpl workingSender = new JavaMailSenderImpl() {
            @Override
            public void send(MimeMessage mimeMessage) {
                try {
                    sentSubject.set(mimeMessage.getSubject());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        };

        var service = new EmailService(workingSender, env);
        ReflectionTestUtils.setField(service, "fromEmail", "store@example.com");
        ReflectionTestUtils.setField(service, "mailPassword", "abcdabcdabcdabcd");

        service.sendAccountVerificationOtpEmail("customer@example.com", "654321");
        assertEquals("[PixelCore PC Store] Mã OTP xác thực email tài khoản", sentSubject.get());

        service.sendRegistrationOtpEmail("newuser@example.com", "999888");
        assertEquals("[PixelCore PC Store] Mã OTP xác thực đăng ký tài khoản", sentSubject.get());

        service.sendPasswordChangeOtpEmail("customer@example.com", "112233");
        assertEquals("[PixelCore PC Store] Mã xác thực OTP đổi mật khẩu", sentSubject.get());

        JavaMailSenderImpl failingSender = new JavaMailSenderImpl() {
            @Override
            public void send(MimeMessage mimeMessage) {
                throw new MailSendException("Authentication failed");
            }
        };
        var failingService = new EmailService(failingSender, env);
        ReflectionTestUtils.setField(failingService, "fromEmail", "store@example.com");
        ReflectionTestUtils.setField(failingService, "mailPassword", "wrongpass");

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> failingService.sendAccountVerificationOtpEmail("customer@example.com", "654321")
        );
        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatusCode());
    }
}
