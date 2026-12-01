package iuh.fit.nhom16.pcstore.sales.service;

import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.*;
import iuh.fit.nhom16.pcstore.sales.model.OrderStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Tạo tiêu đề và nội dung HTML chi tiết đơn hàng cho email thông báo khách hàng.
 */
@Component
public class OrderEmailBuilder {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_TIME_VN =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(VIETNAM_ZONE);
    private static final Locale VI_LOCALE = Locale.forLanguageTag("vi-VN");

    private final String frontendBaseUrl;

    public OrderEmailBuilder(@Value("${app.frontend.base-url:http://localhost:5173}") String frontendBaseUrl) {
        String base = (frontendBaseUrl == null || frontendBaseUrl.isBlank())
                ? "http://localhost:5173"
                : frontendBaseUrl.trim().replaceAll("/+$", "");
        this.frontendBaseUrl = base;
    }

    public record BuiltEmail(String subject, String htmlBody) { }

    public BuiltEmail build(OrderNotification event, Order order) {
        String displayCode = shortCode(order != null ? order.code() : event.code());
        String fullCode = order != null ? order.code() : event.code();
        String ordersUrl = frontendBaseUrl + "/orders";

        return switch (event.kind()) {
            case PAYMENT_PAID_VNPAY -> buildRichOrderEmail(
                    "[PixelCore PC Store] Xác nhận thanh toán thành công đơn hàng #" + displayCode,
                    "Thanh toán thành công",
                    "#dcfce7", "#166534",
                    "Cảm ơn bạn đã thanh toán đơn hàng qua VNPay. Đơn hàng của bạn đã được xác nhận và đang chuẩn bị đóng gói.",
                    event, order, fullCode, ordersUrl
            );
            case ORDER_PLACED_COD -> buildRichOrderEmail(
                    "[PixelCore PC Store] Xác nhận tiếp nhận đơn hàng #" + displayCode + " (COD)",
                    "Đã tiếp nhận đơn hàng",
                    "#dbeafe", "#1d4ed8",
                    "Đơn hàng của bạn đã được ghi nhận. Nhân viên cửa hàng sẽ sớm xác nhận và giao hàng đến bạn.",
                    event, order, fullCode, ordersUrl
            );
            case PAYMENT_REVIEW_REQUIRED -> buildRichOrderEmail(
                    "[PixelCore PC Store] Cần đối soát giao dịch đơn hàng #" + displayCode,
                    "Chờ đối soát hoàn tiền",
                    "#fef3c7", "#92400e",
                    "Hệ thống ghi nhận giao dịch VNPay thành công sau khi đơn hàng đã hết hạn/hủy. Bộ phận CSKH sẽ liên hệ đối soát và hỗ trợ hoàn tiền cho bạn.",
                    event, order, fullCode, ordersUrl
            );
            case STATUS_UPDATED -> buildRichOrderEmail(
                    "[PixelCore PC Store] Cập nhật đơn hàng #" + displayCode + ": " + statusLabel(event.status()),
                    statusLabel(event.status()),
                    badgeBackground(event.status()), badgeTextColor(event.status()),
                    "Trạng thái đơn hàng của bạn vừa được cập nhật thành \"" + statusLabel(event.status()) + "\".",
                    event, order, fullCode, ordersUrl
            );
        };
    }

    private BuiltEmail buildRichOrderEmail(
            String subject,
            String badgeText,
            String badgeBg,
            String badgeColor,
            String introText,
            OrderNotification event,
            Order order,
            String fullCode,
            String ordersUrl
    ) {
        String recipientName = order != null && order.recipient() != null ? order.recipient() : "Quý khách";
        String orderTime = order != null && order.createdAt() != null
                ? DATE_TIME_VN.format(order.createdAt()) + " (GMT+7)"
                : DATE_TIME_VN.format(Instant.now()) + " (GMT+7)";
        String paymentMethodText = order != null ? paymentMethodLabel(order.paymentMethod()) : "Trực tuyến";
        String paymentStatusText = order != null ? paymentStatusLabel(order.paymentStatus()) : statusLabel(event.status());
        String orderStatusText = order != null ? statusLabel(order.status().name()) : statusLabel(event.status());

        StringBuilder paymentExtraRows = new StringBuilder();
        if (event.transactionNo() != null && !event.transactionNo().isBlank()) {
            paymentExtraRows.append(detailRow("Mã giao dịch VNPay:", "<code>" + escapeHtml(event.transactionNo()) + "</code>"));
        }
        if (event.bankCode() != null && !event.bankCode().isBlank()) {
            paymentExtraRows.append(detailRow("Ngân hàng thanh toán:", escapeHtml(event.bankCode())));
        }

        String shippingSection = "";
        String itemsSection = "";
        String summarySection = "";

        if (order != null) {
            shippingSection = """
                <div class="section">
                    <div class="section-title">Thông tin nhận hàng</div>
                    <table class="info-table" width="100%" cellpadding="0" cellspacing="0">
                        {{SHIPPING_ROWS}}
                    </table>
                </div>
                """
                    .replace("{{SHIPPING_ROWS}}",
                            detailRow("Người nhận:", "<strong>" + escapeHtml(order.recipient()) + "</strong>")
                                    + detailRow("Số điện thoại:", escapeHtml(order.phone()))
                                    + detailRow("Hình thức giao:", escapeHtml(shippingMethodLabel(order.shippingMethod())))
                                    + detailRow("Địa chỉ giao hàng:", escapeHtml(order.address()))
                    );

            StringBuilder itemRows = new StringBuilder();
            if (order.items() != null) {
                for (Line item : order.items()) {
                    itemRows.append("""
                        <tr>
                            <td class="item-cell">
                                <div class="item-name">{{ITEM_NAME}}</div>
                                <div class="item-meta">SKU: {{ITEM_SKU}} &middot; {{WARRANTY}}</div>
                            </td>
                            <td class="item-qty">{{QTY}}</td>
                            <td class="item-price">{{UNIT_PRICE}}</td>
                            <td class="item-total">{{LINE_TOTAL}}</td>
                        </tr>
                        """
                            .replace("{{ITEM_NAME}}", escapeHtml(item.name()))
                            .replace("{{ITEM_SKU}}", escapeHtml(item.sku()))
                            .replace("{{WARRANTY}}", item.warrantyMonths() > 0
                                    ? "Bảo hành " + item.warrantyMonths() + " tháng"
                                    : "Không áp dụng bảo hành")
                            .replace("{{QTY}}", String.valueOf(item.quantity()))
                            .replace("{{UNIT_PRICE}}", formatVnd(item.unitPrice()))
                            .replace("{{LINE_TOTAL}}", formatVnd(item.subtotal()))
                    );
                }
            }

            itemsSection = """
                <div class="section">
                    <div class="section-title">Chi tiết sản phẩm</div>
                    <table class="items-table" width="100%" cellpadding="0" cellspacing="0">
                        <thead>
                            <tr>
                                <th align="left">Sản phẩm</th>
                                <th align="center">SL</th>
                                <th align="right">Đơn giá</th>
                                <th align="right">Thành tiền</th>
                            </tr>
                        </thead>
                        <tbody>
                            {{ITEM_ROWS}}
                        </tbody>
                    </table>
                </div>
                """.replace("{{ITEM_ROWS}}", itemRows.toString());

            BigDecimal subtotal = order.subtotal() != null ? order.subtotal() : BigDecimal.ZERO;
            BigDecimal shippingFee = order.shippingFee() != null ? order.shippingFee() : BigDecimal.ZERO;
            BigDecimal discount = order.discountAmount() != null ? order.discountAmount() : BigDecimal.ZERO;
            BigDecimal total = order.total() != null ? order.total() : BigDecimal.ZERO;

            StringBuilder priceRows = new StringBuilder();
            priceRows.append(detailRow("Tạm tính:", formatVnd(subtotal)));
            if (discount.compareTo(BigDecimal.ZERO) > 0) {
                String voucherSuffix = (order.voucherCode() != null && !order.voucherCode().isBlank())
                        ? " (" + escapeHtml(order.voucherCode()) + ")"
                        : "";
                priceRows.append(detailRow("Giảm giá" + voucherSuffix + ":",
                        "<span style=\"color:#15803d;\">-" + formatVnd(discount) + "</span>"));
            }
            priceRows.append(detailRow("Phí vận chuyển:",
                    shippingFee.compareTo(BigDecimal.ZERO) == 0 ? "Miễn phí" : formatVnd(shippingFee)));
            priceRows.append(detailRow("Tổng thanh toán:",
                    "<span class=\"grand-total\">" + formatVnd(total) + "</span>"));

            summarySection = """
                <div class="section summary-box">
                    <table class="info-table" width="100%" cellpadding="0" cellspacing="0">
                        {{PRICE_ROWS}}
                    </table>
                </div>
                """.replace("{{PRICE_ROWS}}", priceRows.toString());
        }

        String orderRows = detailRow("Mã đơn hàng:", "<code>" + escapeHtml(fullCode) + "</code>")
                + detailRow("Thời gian đặt:", escapeHtml(orderTime))
                + detailRow("Phương thức:", escapeHtml(paymentMethodText))
                + detailRow("Trạng thái đơn:", "<strong>" + escapeHtml(orderStatusText) + "</strong>")
                + detailRow("Thanh toán:", "<strong>" + escapeHtml(paymentStatusText) + "</strong>")
                + paymentExtraRows;

        String template = """
            <!DOCTYPE html>
            <html lang="vi">
            <head>
                <meta charset="UTF-8">
                <style>
                    body { font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif; background-color: #f1f5f9; margin: 0; padding: 24px 12px; color: #0f172a; }
                    .container { max-width: 640px; margin: 0 auto; background: #ffffff; border-radius: 14px; border: 1px solid #e2e8f0; overflow: hidden; box-shadow: 0 4px 12px rgba(15,23,42,0.06); }
                    .header { background: linear-gradient(135deg, #0f172a 0%, #0284c7 100%); padding: 24px 28px; color: #ffffff; }
                    .header-brand { font-size: 20px; font-weight: 800; letter-spacing: 0.6px; margin: 0; }
                    .header-sub { font-size: 13px; color: #bae6fd; margin: 4px 0 0; }
                    .content { padding: 26px 28px; }
                    .badge { display: inline-block; padding: 6px 12px; border-radius: 999px; font-size: 12px; font-weight: 700; background: {{BADGE_BG}}; color: {{BADGE_COLOR}}; margin-bottom: 12px; }
                    .greeting { font-size: 16px; margin: 0 0 8px; }
                    .intro { font-size: 14px; color: #475569; margin: 0 0 20px; line-height: 1.55; }
                    .section { margin-top: 18px; border: 1px solid #e2e8f0; border-radius: 10px; padding: 14px 16px; background: #ffffff; }
                    .summary-box { background: #f8fafc; }
                    .section-title { font-size: 13px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.4px; color: #0284c7; margin: 0 0 10px; border-bottom: 1px solid #e2e8f0; padding-bottom: 6px; }
                    .info-table td { padding: 5px 0; font-size: 13.5px; vertical-align: top; }
                    .info-label { color: #64748b; width: 42%; padding-right: 10px; }
                    .info-value { color: #0f172a; text-align: right; word-break: break-word; }
                    .items-table { border-collapse: collapse; width: 100%; }
                    .items-table th { font-size: 12px; color: #64748b; border-bottom: 1px solid #cbd5e1; padding: 6px 4px 8px; }
                    .items-table td { border-bottom: 1px solid #f1f5f9; padding: 10px 4px; font-size: 13px; vertical-align: top; }
                    .item-name { font-weight: 600; color: #0f172a; }
                    .item-meta { font-size: 11.5px; color: #64748b; margin-top: 2px; }
                    .item-qty { text-align: center; white-space: nowrap; }
                    .item-price, .item-total { text-align: right; white-space: nowrap; }
                    .item-total { font-weight: 600; }
                    .grand-total { font-size: 17px; font-weight: 800; color: #0284c7; }
                    .cta-wrap { text-align: center; margin-top: 24px; }
                    .cta-btn { display: inline-block; padding: 12px 24px; background: #2563eb; color: #ffffff !important; text-decoration: none; border-radius: 8px; font-weight: 700; font-size: 14px; }
                    .footer { background: #f8fafc; border-top: 1px solid #e2e8f0; padding: 16px 24px; text-align: center; font-size: 12px; color: #94a3b8; line-height: 1.5; }
                    code { background: #f1f5f9; padding: 2px 6px; border-radius: 4px; font-family: Consolas, monospace; font-size: 12.5px; }
                </style>
            </head>
            <body>
                <div class="container">
                    <div class="header">
                        <div class="header-brand">PIXELCORE PC STORE</div>
                        <div class="header-sub">Hệ thống máy tính &amp; linh kiện chính hãng</div>
                    </div>
                    <div class="content">
                        <div class="badge">{{BADGE_TEXT}}</div>
                        <p class="greeting">Xin chào <strong>{{RECIPIENT_NAME}}</strong>,</p>
                        <p class="intro">{{INTRO_TEXT}}</p>

                        <div class="section">
                            <div class="section-title">Thông tin đơn hàng</div>
                            <table class="info-table" width="100%" cellpadding="0" cellspacing="0">
                                {{ORDER_ROWS}}
                            </table>
                        </div>

                        {{SHIPPING_SECTION}}
                        {{ITEMS_SECTION}}
                        {{SUMMARY_SECTION}}

                        <div class="cta-wrap">
                            <a class="cta-btn" href="{{ORDERS_URL}}">Xem đơn hàng của tôi</a>
                        </div>
                    </div>
                    <div class="footer">
                        Nếu cần hỗ trợ về đơn hàng, vui lòng phản hồi email này hoặc kiểm tra trực tiếp tại mục Đơn hàng trên PixelCore.<br>
                        &copy; 2026 PixelCore PC Store.
                    </div>
                </div>
            </body>
            </html>
            """;

        String html = template
                .replace("{{BADGE_BG}}", badgeBg)
                .replace("{{BADGE_COLOR}}", badgeColor)
                .replace("{{BADGE_TEXT}}", escapeHtml(badgeText))
                .replace("{{RECIPIENT_NAME}}", escapeHtml(recipientName))
                .replace("{{INTRO_TEXT}}", escapeHtml(introText))
                .replace("{{ORDER_ROWS}}", orderRows)
                .replace("{{SHIPPING_SECTION}}", shippingSection)
                .replace("{{ITEMS_SECTION}}", itemsSection)
                .replace("{{SUMMARY_SECTION}}", summarySection)
                .replace("{{ORDERS_URL}}", escapeHtml(ordersUrl));

        return new BuiltEmail(subject, html);
    }

    private static String detailRow(String label, String htmlValue) {
        return "<tr><td class=\"info-label\">" + escapeHtml(label) + "</td><td class=\"info-value\">" + htmlValue + "</td></tr>";
    }

    static String shortCode(String code) {
        if (code == null || code.length() <= 16) {
            return code == null ? "" : code;
        }
        String raw = code.startsWith("PC-") ? code.substring(3) : code;
        return "PC-" + raw.substring(0, 4).toUpperCase() + "-" + raw.substring(raw.length() - 4).toUpperCase();
    }

    static String formatVnd(BigDecimal amount) {
        NumberFormat nf = NumberFormat.getInstance(VI_LOCALE);
        nf.setMaximumFractionDigits(0);
        return nf.format(amount == null ? BigDecimal.ZERO : amount) + " ₫";
    }

    static String paymentMethodLabel(PaymentMethod method) {
        if (method == null) return "Không xác định";
        return switch (method) {
            case VNPAY -> "Thanh toán trực tuyến (VNPay)";
            case COD -> "Thanh toán khi nhận hàng (COD)";
        };
    }

    static String shippingMethodLabel(ShippingMethod method) {
        if (method == null) return "Vận chuyển nhanh";
        return switch (method) {
            case EXPRESS -> "Vận chuyển nhanh";
            case INSTANT -> "Ship hỏa tốc 2h";
            case STORE_PICKUP -> "Nhận tại cửa hàng";
        };
    }

    static String paymentStatusLabel(String paymentStatus) {
        if (paymentStatus == null) return "Chưa xác định";
        return switch (paymentStatus.toUpperCase(Locale.ROOT)) {
            case "PAID" -> "Đã thanh toán";
            case "UNPAID" -> "Chưa thanh toán";
            case "FAILED" -> "Thanh toán thất bại";
            case "REVIEW_REQUIRED" -> "Cần đối soát hoàn tiền";
            case "CANCELLED" -> "Đã hủy";
            case "EXPIRED" -> "Hết hạn";
            default -> paymentStatus;
        };
    }

    static String statusLabel(String status) {
        if (status == null) return "Không xác định";
        return switch (status.toUpperCase(Locale.ROOT)) {
            case "PENDING_PAYMENT" -> "Chờ thanh toán";
            case "PENDING_CONFIRMATION" -> "Chờ xác nhận";
            case "CONFIRMED" -> "Đã xác nhận";
            case "PROCESSING" -> "Đang chuẩn bị hàng";
            case "SHIPPING" -> "Đang giao hàng";
            case "DELIVERED" -> "Đã giao hàng";
            case "COMPLETED" -> "Hoàn tất";
            case "CANCELLED" -> "Đã hủy";
            case "EXPIRED" -> "Hết hạn";
            default -> status;
        };
    }

    private static String badgeBackground(String status) {
        if (OrderStatus.COMPLETED.name().equalsIgnoreCase(status)
                || OrderStatus.DELIVERED.name().equalsIgnoreCase(status)) {
            return "#dcfce7";
        }
        if (OrderStatus.CANCELLED.name().equalsIgnoreCase(status)
                || OrderStatus.EXPIRED.name().equalsIgnoreCase(status)) {
            return "#fee2e2";
        }
        return "#dbeafe";
    }

    private static String badgeTextColor(String status) {
        if (OrderStatus.COMPLETED.name().equalsIgnoreCase(status)
                || OrderStatus.DELIVERED.name().equalsIgnoreCase(status)) {
            return "#166534";
        }
        if (OrderStatus.CANCELLED.name().equalsIgnoreCase(status)
                || OrderStatus.EXPIRED.name().equalsIgnoreCase(status)) {
            return "#991b1b";
        }
        return "#1d4ed8";
    }

    public static String escapeHtml(String value) {
        if (value == null) return "";
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
