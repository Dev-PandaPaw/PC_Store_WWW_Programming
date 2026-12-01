package iuh.fit.nhom16.pcstore.identity.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserAddressRequest(
        @Size(max = 60, message = "Tên gợi nhớ tối đa 60 ký tự")
        String label,

        @NotBlank(message = "Tên người nhận không được để trống")
        @Size(min = 2, max = 100, message = "Tên người nhận phải từ 2 đến 100 ký tự")
        String recipientName,

        @NotBlank(message = "Số điện thoại nhận hàng không được để trống")
        String phone,

        @NotBlank(message = "Tỉnh / Thành phố không được để trống")
        @Size(max = 100, message = "Tỉnh / Thành phố tối đa 100 ký tự")
        String province,

        @NotBlank(message = "Quận / Huyện không được để trống")
        @Size(max = 100, message = "Quận / Huyện tối đa 100 ký tự")
        String district,

        @NotBlank(message = "Phường / Xã không được để trống")
        @Size(max = 100, message = "Phường / Xã tối đa 100 ký tự")
        String ward,

        @NotBlank(message = "Địa chỉ chi tiết không được để trống")
        @Size(min = 2, max = 255, message = "Địa chỉ chi tiết phải từ 2 đến 255 ký tự")
        String addressLine,

        @JsonProperty("isDefault")
        boolean isDefault
) { }
