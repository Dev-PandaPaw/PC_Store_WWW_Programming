package iuh.fit.nhom16.pcstore.sales;

import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.*;
import iuh.fit.nhom16.pcstore.sales.model.OrderStatus;
import iuh.fit.nhom16.pcstore.sales.repository.OrderRepository;
import iuh.fit.nhom16.pcstore.sales.service.OrderEmailBuilder;
import iuh.fit.nhom16.pcstore.sales.service.OrderNotification;
import iuh.fit.nhom16.pcstore.sales.service.OrderNotificationListener;
import jakarta.mail.Address;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.env.MockEnvironment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class OrderEmailBuilderTest {

    private Order sampleOrder(UUID orderId, PaymentMethod method, OrderStatus status, String paymentStatus) {
        Line item = new Line(
                UUID.randomUUID(),
                "PC Gaming <RTX 4060>",
                "PC-RTX4060",
                new BigDecimal("18000000"),
                1,
                24
        );
        return new Order(
                orderId,
                "PC-1234567890abcdef",
                UUID.randomUUID(),
                "buyer@example.com",
                "Nguyễn Văn A",
                "0912345678",
                "12 Nguyễn Văn Bảo, Phường 4, Quận Gò Vấp, Thành phố Hồ Chí Minh",
                79,
                764,
                26890,
                ShippingMethod.EXPRESS,
                method,
                status,
                paymentStatus,
                "HELD",
                1L,
                Instant.now().plusSeconds(1800),
                Instant.now(),
                new BigDecimal("18000000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "PIXEL200K",
                null,
                new BigDecimal("200000"),
                new BigDecimal("17800000"),
                List.of(item),
                List.of()
        );
    }

    @Test
    void buildsVnpayPaidEmailWithFullOrderItemsTransactionAndEscapedHtml() {
        OrderEmailBuilder builder = new OrderEmailBuilder("http://localhost:5173/");
        UUID orderId = UUID.randomUUID();
        Order order = sampleOrder(orderId, PaymentMethod.VNPAY, OrderStatus.CONFIRMED, "PAID");
        OrderNotification event = OrderNotification.paymentPaidVnpay(
                orderId, "buyer@example.com", order.code(), "14567890", "NCB", "ref-001");

        OrderEmailBuilder.BuiltEmail built = builder.build(event, order);

        assertTrue(built.subject().contains("Xác nhận thanh toán thành công"));
        assertTrue(built.subject().contains("#PC-1234-CDEF"));
        assertTrue(built.htmlBody().contains("14567890"));
        assertTrue(built.htmlBody().contains("NCB"));
        assertTrue(built.htmlBody().contains("PC Gaming &lt;RTX 4060&gt;"));
        assertTrue(built.htmlBody().contains("PC-RTX4060"));
        assertTrue(built.htmlBody().contains("Bảo hành 24 tháng"));
        assertTrue(built.htmlBody().contains("PIXEL200K"));
        assertTrue(built.htmlBody().contains("http://localhost:5173/orders"));
        assertTrue(built.htmlBody().contains("Đã thanh toán"));
        assertFalse(built.htmlBody().contains("{{"));
    }

    @Test
    void listenerSendsHtmlEmailWithConfiguredSenderAndNeverThrowsOnSmtpFailure() throws Exception {
        UUID orderId = UUID.randomUUID();
        Order order = sampleOrder(orderId, PaymentMethod.VNPAY, OrderStatus.CONFIRMED, "PAID");
        OrderRepository orderRepo = new OrderRepository(new JdbcTemplate()) {
            @Override
            public Order get(UUID id, boolean lock) {
                return order;
            }
        };

        AtomicReference<String> capturedSubject = new AtomicReference<>();
        AtomicReference<Address[]> capturedFrom = new AtomicReference<>();
        AtomicReference<Address[]> capturedTo = new AtomicReference<>();

        JavaMailSenderImpl workingSender = new JavaMailSenderImpl() {
            @Override
            public void send(MimeMessage mimeMessage) {
                try {
                    capturedSubject.set(mimeMessage.getSubject());
                    capturedFrom.set(mimeMessage.getFrom());
                    capturedTo.set(mimeMessage.getAllRecipients());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        };

        var env = new MockEnvironment();
        env.setActiveProfiles("local");

        var listener = new OrderNotificationListener(
                providerOf(workingSender),
                orderRepo,
                new OrderEmailBuilder("http://localhost:5173"),
                env,
                "store@example.com",
                "16charapppass123"
        );

        OrderNotification event = OrderNotification.paymentPaidVnpay(
                orderId, "buyer@example.com", order.code(), "14567890", "NCB", "ref-001");
        listener.send(event);

        assertNotNull(capturedSubject.get());
        assertTrue(capturedSubject.get().contains("Xác nhận thanh toán thành công"));
        assertEquals("store@example.com", ((jakarta.mail.internet.InternetAddress) capturedFrom.get()[0]).getAddress());
        assertEquals("buyer@example.com", capturedTo.get()[0].toString());

        JavaMailSenderImpl failingSender = new JavaMailSenderImpl() {
            @Override
            public void send(MimeMessage mimeMessage) {
                throw new MailSendException("SMTP down");
            }
        };
        var resilientListener = new OrderNotificationListener(
                providerOf(failingSender),
                orderRepo,
                new OrderEmailBuilder("http://localhost:5173"),
                env,
                "store@example.com",
                "16charapppass123"
        );
        assertDoesNotThrow(() -> resilientListener.send(event));
    }

    private static ObjectProvider<JavaMailSender> providerOf(JavaMailSender sender) {
        return new ObjectProvider<>() {
            @Override
            public JavaMailSender getObject(Object... args) { return sender; }
            @Override
            public JavaMailSender getIfAvailable() { return sender; }
            @Override
            public JavaMailSender getIfUnique() { return sender; }
            @Override
            public JavaMailSender getObject() { return sender; }
            @Override
            public Iterator<JavaMailSender> iterator() { return List.of(sender).iterator(); }
        };
    }
}
