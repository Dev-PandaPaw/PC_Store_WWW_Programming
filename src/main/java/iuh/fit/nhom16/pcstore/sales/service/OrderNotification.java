package iuh.fit.nhom16.pcstore.sales.service;

import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.Order;

import java.util.UUID;

public record OrderNotification(
        UUID orderId,
        String email,
        String code,
        String status,
        NotificationKind kind,
        String transactionNo,
        String bankCode,
        String txnRef
) {
    public enum NotificationKind {
        ORDER_PLACED_COD,
        PAYMENT_PAID_VNPAY,
        PAYMENT_REVIEW_REQUIRED,
        STATUS_UPDATED
    }

    public OrderNotification(String email, String code, String status) {
        this(null, email, code, status, NotificationKind.STATUS_UPDATED, null, null, null);
    }

    public static OrderNotification orderPlacedCod(Order order) {
        return new OrderNotification(
                order.id(),
                order.email(),
                order.code(),
                order.status().name(),
                NotificationKind.ORDER_PLACED_COD,
                null,
                null,
                null
        );
    }

    public static OrderNotification paymentPaidVnpay(
            UUID orderId, String email, String code, String transactionNo, String bankCode, String txnRef) {
        return new OrderNotification(
                orderId,
                email,
                code,
                "CONFIRMED",
                NotificationKind.PAYMENT_PAID_VNPAY,
                transactionNo,
                bankCode,
                txnRef
        );
    }

    public static OrderNotification paymentReviewRequired(
            UUID orderId, String email, String code, String transactionNo, String bankCode, String txnRef) {
        return new OrderNotification(
                orderId,
                email,
                code,
                "REVIEW_REQUIRED",
                NotificationKind.PAYMENT_REVIEW_REQUIRED,
                transactionNo,
                bankCode,
                txnRef
        );
    }

    public static OrderNotification statusUpdated(Order order, String newStatus) {
        return new OrderNotification(
                order.id(),
                order.email(),
                order.code(),
                newStatus,
                NotificationKind.STATUS_UPDATED,
                null,
                null,
                null
        );
    }
}
