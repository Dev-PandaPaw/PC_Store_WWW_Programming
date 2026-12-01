package iuh.fit.nhom16.pcstore.sales.service;

import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.Order;
import iuh.fit.nhom16.pcstore.sales.repository.OrderRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class OrderNotificationListener {
    private static final Logger log = LoggerFactory.getLogger(OrderNotificationListener.class);

    private final ObjectProvider<JavaMailSender> sender;
    private final OrderRepository orders;
    private final OrderEmailBuilder emailBuilder;
    private final Environment environment;
    private final String fromEmail;
    private final String mailPassword;

    @Autowired
    public OrderNotificationListener(
            ObjectProvider<JavaMailSender> sender,
            OrderRepository orders,
            OrderEmailBuilder emailBuilder,
            Environment environment,
            @Value("${spring.mail.username:}") String fromEmail,
            @Value("${spring.mail.password:}") String mailPassword) {
        this.sender = sender;
        this.orders = orders;
        this.emailBuilder = emailBuilder;
        this.environment = environment;
        this.fromEmail = fromEmail;
        this.mailPassword = mailPassword;
    }

    public OrderNotificationListener(ObjectProvider<JavaMailSender> sender) {
        this(sender, null, new OrderEmailBuilder("http://localhost:5173"), null, "", "");
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(OrderNotification event) {
        if (event == null || event.email() == null || event.email().isBlank() || !event.email().contains("@")) {
            return;
        }
        try {
            Order order = (event.orderId() != null && orders != null)
                    ? loadOrderSafely(event)
                    : null;
            OrderEmailBuilder.BuiltEmail built = emailBuilder.build(event, order);

            JavaMailSender mail = sender != null ? sender.getIfAvailable() : null;
            boolean smtpConfigured = mail != null
                    && fromEmail != null && !fromEmail.isBlank()
                    && mailPassword != null && !mailPassword.isBlank();

            if (!smtpConfigured) {
                boolean isLocalDemo = environment == null
                        || environment.acceptsProfiles(Profiles.of("local", "default", "test", "order-fixtures"));
                if (isLocalDemo) {
                    log.info("[LOCAL DEMO ORDER EMAIL] Order: {} | Kind: {} | Subject: {}",
                            event.code(), event.kind(), built.subject());
                }
                return;
            }

            MimeMessage mimeMessage = mail.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            helper.setFrom(fromEmail, "PixelCore PC Store");
            helper.setTo(event.email().trim());
            helper.setSubject(built.subject());
            helper.setText(built.htmlBody(), true);

            mail.send(mimeMessage);
            log.info("Order email sent successfully: orderCode={}, kind={}", event.code(), event.kind());
        } catch (Exception ex) {
            // Do not log customer PII or SMTP credentials. The order/payment has already committed.
            log.warn("Order email failed for {} ({}): {}", event.code(), event.kind(), ex.getClass().getSimpleName());
        }
    }

    private Order loadOrderSafely(OrderNotification event) {
        try {
            return orders.get(event.orderId(), false);
        } catch (Exception ex) {
            log.warn("Could not load full order details for notification {}: {}", event.code(), ex.getClass().getSimpleName());
            return null;
        }
    }
}
