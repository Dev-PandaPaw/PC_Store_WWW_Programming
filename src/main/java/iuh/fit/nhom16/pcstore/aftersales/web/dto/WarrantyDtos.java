package iuh.fit.nhom16.pcstore.aftersales.web.dto;

import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyIssueType;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyServiceMethod;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyStatus;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class WarrantyDtos {
    private WarrantyDtos() { }

    public record EligibleWarrantyItem(
            UUID orderId,
            String orderCode,
            Instant orderCreatedAt,
            Instant warrantyStartAt,
            Instant warrantyExpiresAt,
            int warrantyMonths,
            boolean warrantyActive,
            long daysRemaining,
            UUID productId,
            String productName,
            String productSku,
            int purchasedQuantity,
            int openWarrantyQuantity,
            int remainingWarrantyQuantity
    ) { }

    public record CreateWarrantyRequest(
            @NotNull(message = "Vui lòng chọn đơn hàng.")
            UUID orderId,

            @NotNull(message = "Vui lòng chọn sản phẩm cần bảo hành.")
            UUID productId,

            @Min(value = 1, message = "Số lượng bảo hành tối thiểu là 1.")
            @Max(value = 99, message = "Số lượng bảo hành tối đa là 99.")
            int quantity,

            @Size(max = 100, message = "Số serial tối đa 100 ký tự.")
            String serialNumber,

            @NotNull(message = "Vui lòng chọn loại lỗi gặp phải.")
            WarrantyIssueType issueType,

            @NotBlank(message = "Vui lòng mô tả chi tiết tình trạng lỗi.")
            @Size(min = 10, max = 2000, message = "Mô tả lỗi cần từ 10 đến 2000 ký tự.")
            String issueDescription,

            @NotNull(message = "Vui lòng chọn hình thức tiếp nhận bảo hành.")
            WarrantyServiceMethod serviceMethod,

            @NotBlank(message = "Họ tên người liên hệ không được để trống.")
            @Size(min = 2, max = 150, message = "Họ tên người liên hệ từ 2 đến 150 ký tự.")
            String contactName,

            @NotBlank(message = "Số điện thoại liên hệ không được để trống.")
            String contactPhone,

            @Size(max = 500, message = "Địa chỉ nhận trả bảo hành tối đa 500 ký tự.")
            String returnAddress,

            @Size(max = 5, message = "Đính kèm tối đa 5 hình ảnh minh họa.")
            List<@NotBlank @Size(max = 500) String> imageUrls
    ) { }

    public record CancelWarrantyRequest(
            @Size(max = 500, message = "Lý do hủy tối đa 500 ký tự.")
            String reason
    ) { }

    public record AdminWarrantyTransitionRequest(
            @PositiveOrZero(message = "Phiên bản phiếu bảo hành không hợp lệ.")
            long version,

            @NotNull(message = "Vui lòng chọn trạng thái cập nhật.")
            WarrantyStatus status,

            @Size(max = 100, message = "Số serial tối đa 100 ký tự.")
            String serialNumber,

            @Size(max = 1000, message = "Ghi chú nội bộ tối đa 1000 ký tự.")
            String staffNotes,

            @Size(max = 1000, message = "Kết quả xử lý tối đa 1000 ký tự.")
            String resolutionNotes,

            @NotBlank(message = "Vui lòng nhập ghi chú cập nhật cho khách hàng.")
            @Size(min = 2, max = 1000, message = "Ghi chú cập nhật từ 2 đến 1000 ký tự.")
            String notes
    ) { }

    public record WarrantyEventView(
            String fromStatus,
            String toStatus,
            String toStatusLabel,
            UUID actorId,
            String notes,
            Instant createdAt
    ) { }

    public record WarrantyRequestSummary(
            UUID id,
            String requestCode,
            UUID orderId,
            String orderCode,
            UUID productId,
            String productName,
            String productSku,
            UUID customerId,
            int quantity,
            String serialNumber,
            int warrantyMonths,
            Instant warrantyExpiresAt,
            WarrantyIssueType issueType,
            String issueTypeLabel,
            WarrantyServiceMethod serviceMethod,
            String serviceMethodLabel,
            WarrantyStatus status,
            String statusLabel,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) { }

    public record WarrantyRequestDetail(
            UUID id,
            String requestCode,
            UUID orderId,
            String orderCode,
            UUID productId,
            String productName,
            String productSku,
            UUID customerId,
            int quantity,
            String serialNumber,
            int warrantyMonths,
            Instant warrantyExpiresAt,
            WarrantyIssueType issueType,
            String issueTypeLabel,
            String issueDescription,
            WarrantyServiceMethod serviceMethod,
            String serviceMethodLabel,
            String contactName,
            String contactPhone,
            String returnAddress,
            WarrantyStatus status,
            String statusLabel,
            String staffNotes,
            String resolutionNotes,
            long version,
            Instant createdAt,
            Instant updatedAt,
            List<String> imageUrls,
            List<WarrantyEventView> events
    ) { }

    public record WarrantyAdminPage(List<WarrantyRequestSummary> items, boolean hasNext) { }

    public record WarrantyLookupResult(
            String query,
            List<WarrantyRequestDetail> requests,
            List<EligibleWarrantyItem> items
    ) { }
}
