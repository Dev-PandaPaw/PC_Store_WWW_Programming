package iuh.fit.nhom16.pcstore.identity.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import iuh.fit.nhom16.pcstore.identity.domain.UserAddress;

import java.util.UUID;

public record UserAddressDto(
        UUID id,
        String label,
        String recipientName,
        String phone,
        String province,
        String district,
        String ward,
        String addressLine,
        @JsonProperty("isDefault") boolean isDefault
) {
    public static UserAddressDto fromEntity(UserAddress entity) {
        return new UserAddressDto(
                entity.getId(),
                entity.getLabel(),
                entity.getRecipientName(),
                entity.getPhone(),
                entity.getProvince(),
                entity.getDistrict(),
                entity.getWard(),
                entity.getAddressLine(),
                entity.isDefaultAddress()
        );
    }
}
