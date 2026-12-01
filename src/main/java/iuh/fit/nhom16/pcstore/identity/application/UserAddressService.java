package iuh.fit.nhom16.pcstore.identity.application;

import iuh.fit.nhom16.pcstore.identity.domain.User;
import iuh.fit.nhom16.pcstore.identity.domain.UserAddress;
import iuh.fit.nhom16.pcstore.identity.infrastructure.UserAddressRepository;
import iuh.fit.nhom16.pcstore.identity.infrastructure.UserRepository;
import iuh.fit.nhom16.pcstore.identity.web.dto.UserAddressDto;
import iuh.fit.nhom16.pcstore.identity.web.dto.UserAddressRequest;
import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.Shipping;
import iuh.fit.nhom16.pcstore.sales.exception.OrderException;
import iuh.fit.nhom16.pcstore.sales.service.VietnamAddressRegistry;
import iuh.fit.nhom16.pcstore.sales.service.VietnamAddressRegistry.VerifiedLocation;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class UserAddressService {

    private static final int MAX_ADDRESSES_PER_USER = 20;

    private final UserAddressRepository addressRepository;
    private final UserRepository userRepository;

    public UserAddressService(UserAddressRepository addressRepository, UserRepository userRepository) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<UserAddressDto> list(UUID userId) {
        return addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId)
                .stream()
                .map(UserAddressDto::fromEntity)
                .toList();
    }

    @Transactional
    public UserAddressDto create(UUID userId, UserAddressRequest req) {
        User user = requireUser(userId);
        List<UserAddress> existing = addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId);
        if (existing.size() >= MAX_ADDRESSES_PER_USER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Bạn chỉ có thể lưu tối đa " + MAX_ADDRESSES_PER_USER + " địa chỉ nhận hàng.");
        }

        VerifiedFields verified = validateAndNormalize(
                req.recipientName(), req.phone(), req.province(), req.district(), req.ward(), req.addressLine());

        boolean makeDefault = req.isDefault() || existing.isEmpty();
        if (makeDefault) {
            clearDefaults(existing, null);
        }

        UserAddress address = new UserAddress();
        address.setUserId(userId);
        address.setLabel(normalizeLabel(req.label(), makeDefault));
        applyVerified(address, verified);
        address.setDefaultAddress(makeDefault);
        address.setCreatedAt(Instant.now());
        address.setUpdatedAt(Instant.now());

        UserAddress saved = addressRepository.saveAndFlush(address);
        if (makeDefault) {
            syncDefaultColumnsOnUser(user, saved);
        }
        return UserAddressDto.fromEntity(saved);
    }

    @Transactional
    public UserAddressDto update(UUID userId, UUID addressId, UserAddressRequest req) {
        User user = requireUser(userId);
        List<UserAddress> all = addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId);
        UserAddress target = findOwned(all, addressId);

        VerifiedFields verified = validateAndNormalize(
                req.recipientName(), req.phone(), req.province(), req.district(), req.ward(), req.addressLine());

        boolean becomeDefault = req.isDefault() || target.isDefaultAddress() || all.size() == 1;
        if (becomeDefault && !target.isDefaultAddress()) {
            clearDefaults(all, addressId);
        }

        target.setLabel(normalizeLabel(req.label(), becomeDefault));
        applyVerified(target, verified);
        target.setDefaultAddress(becomeDefault);
        target.setUpdatedAt(Instant.now());

        UserAddress saved = addressRepository.saveAndFlush(target);
        if (saved.isDefaultAddress()) {
            syncDefaultColumnsOnUser(user, saved);
        }
        return UserAddressDto.fromEntity(saved);
    }

    @Transactional
    public UserAddressDto setDefault(UUID userId, UUID addressId) {
        User user = requireUser(userId);
        List<UserAddress> all = addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId);
        UserAddress target = findOwned(all, addressId);

        if (!target.isDefaultAddress()) {
            clearDefaults(all, addressId);
            target.setDefaultAddress(true);
            target.setUpdatedAt(Instant.now());
            target = addressRepository.saveAndFlush(target);
        }
        syncDefaultColumnsOnUser(user, target);
        return UserAddressDto.fromEntity(target);
    }

    @Transactional
    public void delete(UUID userId, UUID addressId) {
        User user = requireUser(userId);
        UserAddress target = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy địa chỉ nhận hàng."));

        boolean wasDefault = target.isDefaultAddress();
        addressRepository.delete(target);
        addressRepository.flush();

        if (wasDefault) {
            List<UserAddress> remaining = addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId);
            if (!remaining.isEmpty()) {
                UserAddress nextDefault = remaining.getFirst();
                nextDefault.setDefaultAddress(true);
                nextDefault.setUpdatedAt(Instant.now());
                nextDefault = addressRepository.saveAndFlush(nextDefault);
                syncDefaultColumnsOnUser(user, nextDefault);
            } else {
                user.setRecipientName(null);
                user.setProvince(null);
                user.setDistrict(null);
                user.setWard(null);
                user.setAddressLine(null);
                userRepository.save(user);
            }
        }
    }

    /**
     * Validates and synchronizes the default address record when the customer updates their profile.
     * Returns canonical administrative names when a complete address is saved, or leaves untouched if blank.
     */
    @Transactional
    public VerifiedLocation syncDefaultFromProfile(User user, String rawPhone) {
        boolean hasAnyAddressField = hasText(user.getProvince())
                || hasText(user.getDistrict())
                || hasText(user.getWard())
                || hasText(user.getAddressLine());
        if (!hasAnyAddressField) {
            return null;
        }

        boolean hasAllAddressFields = hasText(user.getProvince())
                && hasText(user.getDistrict())
                && hasText(user.getWard())
                && hasText(user.getAddressLine());
        String effectivePhone = hasText(rawPhone) ? rawPhone : user.getPhone();
        if (!hasAllAddressFields || !hasText(effectivePhone)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Để lưu địa chỉ mặc định, vui lòng nhập đầy đủ Số điện thoại, Tỉnh/Thành phố, Quận/Huyện, Phường/Xã và Số nhà.");
        }

        String recipient = hasText(user.getRecipientName()) ? user.getRecipientName() : user.getFullName();
        VerifiedFields verified = validateAndNormalize(
                recipient,
                effectivePhone,
                user.getProvince(),
                user.getDistrict(),
                user.getWard(),
                user.getAddressLine()
        );

        user.setRecipientName(verified.recipientName());
        user.setProvince(verified.location().provinceName());
        user.setDistrict(verified.location().districtName());
        user.setWard(verified.location().wardName());
        user.setAddressLine(verified.location().addressLine());

        List<UserAddress> existing = addressRepository.findByUserIdOrderByDefaultAddressDescCreatedAtAsc(user.getId());
        UserAddress defaultAddr = existing.stream()
                .filter(UserAddress::isDefaultAddress)
                .findFirst()
                .orElse(null);

        if (defaultAddr == null) {
            defaultAddr = new UserAddress();
            defaultAddr.setUserId(user.getId());
            defaultAddr.setLabel("Địa chỉ mặc định");
            defaultAddr.setDefaultAddress(true);
            defaultAddr.setCreatedAt(Instant.now());
        }
        applyVerified(defaultAddr, verified);
        defaultAddr.setUpdatedAt(Instant.now());
        addressRepository.save(defaultAddr);
        return verified.location();
    }

    private User requireUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại."));
    }

    private UserAddress findOwned(List<UserAddress> all, UUID addressId) {
        return all.stream()
                .filter(a -> a.getId().equals(addressId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy địa chỉ nhận hàng."));
    }

    private void clearDefaults(List<UserAddress> all, UUID keepId) {
        boolean changed = false;
        Instant now = Instant.now();
        for (UserAddress item : all) {
            if (item.isDefaultAddress() && (keepId == null || !item.getId().equals(keepId))) {
                item.setDefaultAddress(false);
                item.setUpdatedAt(now);
                changed = true;
            }
        }
        if (changed) {
            addressRepository.saveAllAndFlush(all);
        }
    }

    private void syncDefaultColumnsOnUser(User user, UserAddress defaultAddress) {
        user.setRecipientName(defaultAddress.getRecipientName());
        user.setProvince(defaultAddress.getProvince());
        user.setDistrict(defaultAddress.getDistrict());
        user.setWard(defaultAddress.getWard());
        user.setAddressLine(defaultAddress.getAddressLine());
        userRepository.save(user);
    }

    private static VerifiedFields validateAndNormalize(
            String rawRecipient,
            String rawPhone,
            String rawProvince,
            String rawDistrict,
            String rawWard,
            String rawAddressLine
    ) {
        String recipient = rawRecipient == null ? "" : rawRecipient.trim();
        if (recipient.length() < 2 || recipient.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Họ tên người nhận phải từ 2 đến 100 ký tự.");
        }

        String phone = AuthService.normalizePhoneOrNull(rawPhone);
        if (phone == null || !AuthService.isValidVnPhone(phone)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Số điện thoại không đúng định dạng Việt Nam (ví dụ: 0912345678).");
        }

        try {
            VerifiedLocation verified = VietnamAddressRegistry.verify(new Shipping(
                    recipient,
                    phone,
                    rawProvince,
                    rawWard,
                    rawAddressLine,
                    rawDistrict
            ));
            return new VerifiedFields(recipient, phone, verified);
        } catch (OrderException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }

    private static void applyVerified(UserAddress target, VerifiedFields verified) {
        target.setRecipientName(verified.recipientName());
        target.setPhone(verified.phone());
        target.setProvince(verified.location().provinceName());
        target.setDistrict(verified.location().districtName());
        target.setWard(verified.location().wardName());
        target.setAddressLine(verified.location().addressLine());
    }

    private static String normalizeLabel(String rawLabel, boolean isDefault) {
        if (rawLabel != null && !rawLabel.isBlank()) {
            String trimmed = rawLabel.trim();
            return trimmed.length() > 60 ? trimmed.substring(0, 60) : trimmed;
        }
        return isDefault ? "Địa chỉ mặc định" : "Địa chỉ giao hàng";
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private record VerifiedFields(String recipientName, String phone, VerifiedLocation location) { }
}
