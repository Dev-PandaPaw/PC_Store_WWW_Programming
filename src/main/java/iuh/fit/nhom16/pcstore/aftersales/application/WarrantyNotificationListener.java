package iuh.fit.nhom16.pcstore.aftersales.application;

import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyStatus;
import iuh.fit.nhom16.pcstore.sales.service.OrderEmailBuilder;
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

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Component
public class WarrantyNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(WarrantyNotificationListener.class);
    private static final DateTimeFormatter DATE_VN =
            DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final ObjectProvider<JavaMailSender> sender;
    private final Environment environment;
    private final String fromEmail;
    private final String mailPassword;
    private final String frontendBaseUrl;

    @Autowired
    public WarrantyNotificationListener(
            ObjectProvider<JavaMailSender> sender,
            Environment environment,
            @Value("${spring.mail.username:}") String fromEmail,
            @Value("${spring.mail.password:}") String mailPassword,
            @Value("${app.frontend.base-url:http://localhost:5173}") String frontendBaseUrl
    ) {
        this.sender = sender;
        this.environment = environment;
        this.fromEmail = fromEmail;
        this.mailPassword = mailPassword;
        this.frontendBaseUrl = (frontendBaseUrl == null || frontendBaseUrl.isBlank())
                ? "http://localhost:5173"
                : frontendBaseUrl.trim().replaceAll("/+$", "");
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(WarrantyNotification event) {
        if (event == null || event.email() == null || event.email().isBlank() || !event.email().contains("@")) {
            return;
        }
        try {
            String subject = buildSubject(event);
            String html = buildHtml(event);

            JavaMailSender mail = sender != null ? sender.getIfAvailable() : null;
            boolean smtpConfigured = mail != null
                    && fromEmail != null && !fromEmail.isBlank()
                    && mailPassword != null && !mailPassword.isBlank();

            if (!smtpConfigured) {
                boolean isLocalDemo = environment == null
                        || environment.acceptsProfiles(Profiles.of("local", "default", "test", "order-fixtures"));
                if (isLocalDemo) {
                    log.info("[LOCAL DEMO WARRANTY EMAIL] Code: {} | Status: {} | Subject: {}",
                            event.requestCode(), event.status(), subject);
                }
                return;
            }

            MimeMessage mimeMessage = mail.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            helper.setFrom(fromEmail, "PixelCore PC Store");
            helper.setTo(event.email().trim());
            helper.setSubject(subject);
            helper.setText(html, true);
            mail.send(mimeMessage);
            log.info("Warranty email sent successfully: requestCode={}, status={}", event.requestCode(), event.status());
        } catch (Exception ex) {
            log.warn("Warranty email failed for {} ({}): {}", event.requestCode(), event.status(), ex.getClass().getSimpleName());
        }
    }

    String buildSubject(WarrantyNotification event) {
        return "[PixelCore PC Store] Phiếu bảo hành #" + event.requestCode() + " — " + event.status().labelVi();
    }

    String buildHtml(WarrantyNotification event) {
        String intro = switch (event.status()) {
            case SUBMITTED -> "Yêu cầu bảo hành của bạn đã được hệ thống ghi nhận. Bộ phận kỹ thuật sẽ kiểm tra và phản hồi sớm nhất.";
            case APPROVED -> "Yêu cầu bảo hành của bạn đã được duyệt tiếp nhận. Vui lòng giữ sản phẩm nguyên tem/phụ kiện cần thiết theo hướng dẫn bên dưới.";
            case RESOLVED -> "Sản phẩm bảo hành của bạn đã được xử lý xong và đang chuẩn bị bàn giao lại cho bạn.";
            case COMPLETED -> "Phiếu bảo hành của bạn đã hoàn tất và sản phẩm đã được bàn giao lại.";
            case REJECTED -> "Yêu cầu bảo hành của bạn chưa thể tiếp nhận theo chính sách bảo hành. Chi tiết lý do được ghi rõ bên dưới.";
            default -> "Trạng thái phiếu bảo hành của bạn vừa được cập nhật.";
        };

        String badgeBg = event.status() == WarrantyStatus.REJECTED ? "#fee2e2"
                : (event.status() == WarrantyStatus.COMPLETED || event.status() == WarrantyStatus.APPROVED || event.status() == WarrantyStatus.RESOLVED)
                ? "#dcfce7" : "#dbeafe";
        String badgeColor = event.status() == WarrantyStatus.REJECTED ? "#991b1b"
                : (event.status() == WarrantyStatus.COMPLETED || event.status() == WarrantyStatus.APPROVED || event.status() == WarrantyStatus.RESOLVED)
                ? "#166534" : "#1d4ed8";

        String noteBlock = (event.notes() != null && !event.notes().isBlank())
                ? "<p style=\"margin:12px 0 0;padding:12px;background:#f8fafc;border-left:3px solid #2563eb;border-radius:4px;font-size:13px;color:#334155;\"><strong>Ghi chú xử lý:</strong> "
                + OrderEmailBuilder.escapeHtml(event.notes()) + "</p>"
                : "";
        String resolutionBlock = (event.resolutionNotes() != null && !event.resolutionNotes().isBlank())
                ? "<p style=\"margin:8px 0 0;padding:12px;background:#f0fdf4;border-left:3px solid #16a34a;border-radius:4px;font-size:13px;color:#166534;\"><strong>Kết quả kỹ thuật:</strong> "
                + OrderEmailBuilder.escapeHtml(event.resolutionNotes()) + "</p>"
                : "";

        return """
                <!DOCTYPE html>
                <html lang="vi">
                <head><meta charset="UTF-8"><title>Thông báo bảo hành PixelCore</title></head>
                <body style="margin:0;padding:24px;background:#f1f5f9;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Arial,sans-serif;color:#0f172a;">
                  <div style="max-width:600px;margin:0 auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:12px;overflow:hidden;">
                    <div style="background:#0f172a;color:#ffffff;padding:20px 24px;">
                      <div style="font-size:18px;font-weight:700;">PixelCore PC Store</div>
                      <div style="font-size:12px;color:#cbd5e1;margin-top:4px;">Trung tâm Bảo hành &amp; Hậu mãi</div>
                    </div>
                    <div style="padding:24px;">
                      <span style="display:inline-block;padding:4px 12px;border-radius:999px;font-size:12px;font-weight:700;background:{{BADGE_BG}};color:{{BADGE_COLOR}};">{{STATUS_LABEL}}</span>
                      <p style="margin:14px 0 8px;font-size:15px;">Xin chào <strong>{{CUSTOMER_NAME}}</strong>,</p>
                      <p style="margin:0 0 16px;font-size:14px;line-height:1.6;color:#475569;">{{INTRO}}</p>
                      <table width="100%" cellpadding="0" cellspacing="0" style="border-collapse:collapse;font-size:13px;border-top:1px solid #e2e8f0;">
                        <tr><td style="padding:8px 0;color:#64748b;">Mã phiếu bảo hành:</td><td style="padding:8px 0;text-align:right;font-weight:700;">{{REQUEST_CODE}}</td></tr>
                        <tr><td style="padding:8px 0;color:#64748b;">Mã đơn hàng:</td><td style="padding:8px 0;text-align:right;">{{ORDER_CODE}}</td></tr>
                        <tr><td style="padding:8px 0;color:#64748b;">Sản phẩm:</td><td style="padding:8px 0;text-align:right;font-weight:600;">{{PRODUCT_NAME}} (SL: {{QTY}})</td></tr>
                        <tr><td style="padding:8px 0;color:#64748b;">Hình thức tiếp nhận:</td><td style="padding:8px 0;text-align:right;">{{SERVICE_METHOD}}</td></tr>
                        <tr><td style="padding:8px 0;color:#64748b;">Hạn bảo hành:</td><td style="padding:8px 0;text-align:right;">{{EXPIRES_AT}}</td></tr>
                      </table>
                      {{NOTE_BLOCK}}
                      {{RESOLUTION_BLOCK}}
                      <div style="margin-top:22px;text-align:center;">
                        <a href="{{WARRANTIES_URL}}" style="display:inline-block;background:#2563eb;color:#ffffff;text-decoration:none;font-weight:700;font-size:14px;padding:11px 22px;border-radius:8px;">Theo dõi phiếu bảo hành</a>
                      </div>
                    </div>
                  </div>
                </body>
                </html>
                """
                .replace("{{BADGE_BG}}", badgeBg)
                .replace("{{BADGE_COLOR}}", badgeColor)
                .replace("{{STATUS_LABEL}}", OrderEmailBuilder.escapeHtml(event.status().labelVi()))
                .replace("{{CUSTOMER_NAME}}", OrderEmailBuilder.escapeHtml(event.customerName() != null ? event.customerName() : "Quý khách"))
                .replace("{{INTRO}}", OrderEmailBuilder.escapeHtml(intro))
                .replace("{{REQUEST_CODE}}", OrderEmailBuilder.escapeHtml(event.requestCode()))
                .replace("{{ORDER_CODE}}", OrderEmailBuilder.escapeHtml(event.orderCode()))
                .replace("{{PRODUCT_NAME}}", OrderEmailBuilder.escapeHtml(event.productName()))
                .replace("{{QTY}}", String.valueOf(event.quantity()))
                .replace("{{SERVICE_METHOD}}", OrderEmailBuilder.escapeHtml(event.serviceMethod().labelVi()))
                .replace("{{EXPIRES_AT}}", event.warrantyExpiresAt() != null
                        ? DATE_VN.format(event.warrantyExpiresAt()) + " (đến 23:59)"
                        : "N/A")
                .replace("{{NOTE_BLOCK}}", noteBlock)
                .replace("{{RESOLUTION_BLOCK}}", resolutionBlock)
                .replace("{{WARRANTIES_URL}}", frontendBaseUrl + "/warranties");
    }
}
