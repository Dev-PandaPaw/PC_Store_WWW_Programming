package iuh.fit.nhom16.pcstore.aftersales.domain;

import iuh.fit.nhom16.pcstore.sales.exception.OrderException;

public enum WarrantyStatus {
    SUBMITTED("Đã gửi yêu cầu"),
    APPROVED("Đã duyệt tiếp nhận"),
    RECEIVED("Đã nhận sản phẩm"),
    IN_PROGRESS("Đang kiểm tra / sửa chữa"),
    RESOLVED("Đã xử lý xong"),
    COMPLETED("Đã bàn giao hoàn tất"),
    REJECTED("Từ chối bảo hành"),
    CANCELLED("Khách hàng đã hủy");

    private final String labelVi;

    WarrantyStatus(String labelVi) {
        this.labelVi = labelVi;
    }

    public String labelVi() {
        return labelVi;
    }

    /** Returns true while this request occupies purchased quantity so duplicate open tickets cannot exceed bought quantity. */
    public boolean isOpenForQuantity() {
        return this == SUBMITTED
                || this == APPROVED
                || this == RECEIVED
                || this == IN_PROGRESS
                || this == RESOLVED;
    }

    public void requireTransition(WarrantyStatus target, boolean admin) {
        if (target == null) {
            throw OrderException.badRequest("INVALID_WARRANTY_STATE", "Trạng thái bảo hành mục tiêu không hợp lệ.");
        }
        boolean allowed = switch (target) {
            case CANCELLED -> !admin && this == SUBMITTED;
            case APPROVED -> admin && this == SUBMITTED;
            case RECEIVED -> admin && this == APPROVED;
            case IN_PROGRESS -> admin && this == RECEIVED;
            case RESOLVED -> admin && this == IN_PROGRESS;
            case COMPLETED -> admin && this == RESOLVED;
            case REJECTED -> admin && (this == SUBMITTED || this == APPROVED || this == RECEIVED || this == IN_PROGRESS);
            default -> false;
        };
        if (!allowed) {
            throw OrderException.conflict(
                    "INVALID_WARRANTY_STATE",
                    "Không thể chuyển trạng thái phiếu bảo hành từ " + this.labelVi + " sang " + target.labelVi + ".");
        }
    }
}
