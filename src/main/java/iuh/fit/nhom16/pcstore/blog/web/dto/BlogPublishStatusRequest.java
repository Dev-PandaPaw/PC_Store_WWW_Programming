package iuh.fit.nhom16.pcstore.blog.web.dto;

import jakarta.validation.constraints.NotNull;

public record BlogPublishStatusRequest(
        @NotNull(message = "Trạng thái hiển thị không được để trống.")
        Boolean published
) {
}

