package iuh.fit.nhom16.pcstore.identity;

import iuh.fit.nhom16.pcstore.identity.application.UserAddressService;
import iuh.fit.nhom16.pcstore.identity.domain.User;
import iuh.fit.nhom16.pcstore.identity.domain.UserAddress;
import iuh.fit.nhom16.pcstore.identity.infrastructure.UserAddressRepository;
import iuh.fit.nhom16.pcstore.identity.infrastructure.UserRepository;
import iuh.fit.nhom16.pcstore.identity.web.dto.UserAddressDto;
import iuh.fit.nhom16.pcstore.identity.web.dto.UserAddressRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class UserAddressServiceTest {

    private final Map<UUID, User> users = new LinkedHashMap<>();
    private final Map<UUID, UserAddress> store = new LinkedHashMap<>();
    private UUID userId;
    private User user;
    private UserAddressService service;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        user = new User("nhan@pcstore.vn", "hash", "Huỳnh Đoàn Nhân", "0913407875");
        user.setId(userId);
        users.put(userId, user);

        UserRepository userRepo = (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findById" -> Optional.ofNullable(users.get(args[0]));
                    case "save" -> {
                        User saved = (User) args[0];
                        if (saved.getId() == null) saved.setId(UUID.randomUUID());
                        users.put(saved.getId(), saved);
                        yield saved;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );

        UserAddressRepository addressRepo = (UserAddressRepository) Proxy.newProxyInstance(
                UserAddressRepository.class.getClassLoader(),
                new Class<?>[]{UserAddressRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findByUserIdOrderByDefaultAddressDescCreatedAtAsc" -> {
                        UUID uid = (UUID) args[0];
                        yield store.values().stream()
                                .filter(a -> uid.equals(a.getUserId()))
                                .sorted(Comparator
                                        .comparing(UserAddress::isDefaultAddress).reversed()
                                        .thenComparing(UserAddress::getCreatedAt))
                                .toList();
                    }
                    case "findByIdAndUserId" -> {
                        UUID id = (UUID) args[0];
                        UUID uid = (UUID) args[1];
                        UserAddress found = store.get(id);
                        yield found != null && uid.equals(found.getUserId()) ? Optional.of(found) : Optional.empty();
                    }
                    case "findFirstByUserIdAndDefaultAddressTrue" -> {
                        UUID uid = (UUID) args[0];
                        yield store.values().stream()
                                .filter(a -> uid.equals(a.getUserId()) && a.isDefaultAddress())
                                .findFirst();
                    }
                    case "save", "saveAndFlush" -> {
                        UserAddress addr = (UserAddress) args[0];
                        if (addr.getId() == null) addr.setId(UUID.randomUUID());
                        if (addr.getCreatedAt() == null) addr.setCreatedAt(Instant.now());
                        store.put(addr.getId(), addr);
                        yield addr;
                    }
                    case "saveAllAndFlush" -> {
                        @SuppressWarnings("unchecked")
                        Iterable<UserAddress> items = (Iterable<UserAddress>) args[0];
                        List<UserAddress> saved = new ArrayList<>();
                        for (UserAddress item : items) {
                            if (item.getId() == null) item.setId(UUID.randomUUID());
                            store.put(item.getId(), item);
                            saved.add(item);
                        }
                        yield saved;
                    }
                    case "delete" -> {
                        UserAddress target = (UserAddress) args[0];
                        store.remove(target.getId());
                        yield null;
                    }
                    case "flush" -> null;
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );

        service = new UserAddressService(addressRepo, userRepo);
    }

    @Test
    void createsValidatesNormalizesDefaultAndSwitchesBetweenAddresses() {
        UserAddressDto first = service.create(userId, new UserAddressRequest(
                "Nhà riêng",
                "Huỳnh Đoàn Nhân",
                "+84913407875",
                "TP. Hồ Chí Minh",
                "Bình Thạnh",
                "Phường 12",
                "5/12",
                false
        ));

        assertTrue(first.isDefault());
        assertEquals("0913407875", first.phone());
        assertEquals("Thành phố Hồ Chí Minh", first.province());
        assertEquals("Quận Bình Thạnh", first.district());
        assertEquals("Phường 12", first.ward());
        assertEquals("Thành phố Hồ Chí Minh", user.getProvince());
        assertEquals("Quận Bình Thạnh", user.getDistrict());
        assertEquals("Phường 12", user.getWard());

        UserAddressDto second = service.create(userId, new UserAddressRequest(
                "Công ty",
                "Nhân Văn Phòng",
                "0987654321",
                "Thành phố Hồ Chí Minh",
                "Quận 1",
                "Phường Bến Nghé",
                "12 Nguyễn Huệ",
                true
        ));

        assertTrue(second.isDefault());
        List<UserAddressDto> all = service.list(userId);
        assertEquals(2, all.size());
        assertEquals(second.id(), all.getFirst().id());
        assertEquals(1, all.stream().filter(UserAddressDto::isDefault).count());
        assertEquals("Quận 1", user.getDistrict());

        // Switch default back to first
        service.setDefault(userId, first.id());
        assertEquals("Quận Bình Thạnh", user.getDistrict());

        // Delete default (first) -> automatically promotes second and syncs user
        service.delete(userId, first.id());
        List<UserAddressDto> afterDelete = service.list(userId);
        assertEquals(1, afterDelete.size());
        assertTrue(afterDelete.getFirst().isDefault());
        assertEquals("Quận 1", user.getDistrict());

        // Delete last remaining address -> clears default address columns on user
        service.delete(userId, second.id());
        assertTrue(service.list(userId).isEmpty());
        assertNull(user.getProvince());
        assertNull(user.getAddressLine());
    }

    @Test
    void rejectsInvalidWardOrPartialProfileAddressAndSyncsValidProfileAddress() {
        assertThrows(ResponseStatusException.class, () -> service.create(userId, new UserAddressRequest(
                "Sai phường",
                "Nguyễn Văn A",
                "0912345678",
                "Thành phố Hồ Chí Minh",
                "Quận Bình Thạnh",
                "Phường Không Tồn Tại",
                "123 Đường ABC",
                true
        )));

        user.setProvince("Thành phố Hồ Chí Minh");
        user.setDistrict("Quận Gò Vấp");
        user.setWard(null);
        user.setAddressLine("12 Nguyễn Văn Bảo");
        assertThrows(ResponseStatusException.class, () -> service.syncDefaultFromProfile(user, "0913407875"));

        user.setWard("Phường 1");
        service.syncDefaultFromProfile(user, "0913407875");
        List<UserAddressDto> synced = service.list(userId);
        assertEquals(1, synced.size());
        assertTrue(synced.getFirst().isDefault());
        assertEquals("Phường 1", synced.getFirst().ward());
        assertEquals("12 Nguyễn Văn Bảo", synced.getFirst().addressLine());
    }
}
