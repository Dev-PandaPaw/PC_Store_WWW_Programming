package iuh.fit.nhom16.pcstore.sales.security;

import iuh.fit.nhom16.pcstore.cart.security.CartOwnerResolver;
import iuh.fit.nhom16.pcstore.identity.domain.User;
import iuh.fit.nhom16.pcstore.identity.domain.UserAddress;
import iuh.fit.nhom16.pcstore.identity.infrastructure.UserAddressRepository;
import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.Account;
import iuh.fit.nhom16.pcstore.sales.exception.OrderException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Tuple;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

@Component
public class OrderActorResolver {
    private final CartOwnerResolver owners;
    private final EntityManager em;
    private final UserAddressRepository addresses;

    @Autowired
    public OrderActorResolver(CartOwnerResolver owners, EntityManager em, UserAddressRepository addresses) {
        this.owners = owners;
        this.em = em;
        this.addresses = addresses;
    }

    public OrderActorResolver(CartOwnerResolver owners, EntityManager em) {
        this(owners, em, null);
    }

    public UUID resolve(Authentication authentication, HttpSession session) {
        UUID id = owners.resolve(authentication, session);
        if (id == null) throw new OrderException(HttpStatus.UNAUTHORIZED, "LOGIN_REQUIRED", "Vui lòng đăng nhập trước khi đặt hàng.");
        return id;
    }

    public void requireCustomerForRead(UUID id) {
        var rows = em.createQuery("""
                select u.status as accountStatus, r as accountRole from User u
                left join u.roles r where u.id = :id
                """, Tuple.class).setParameter("id", id).getResultList();
        if (rows.isEmpty() || !"ACTIVE".equalsIgnoreCase(rows.getFirst().get("accountStatus", String.class))) {
            throw inactiveAccount();
        }
        boolean customer = rows.stream().map(row -> row.get("accountRole", String.class))
                .anyMatch(role -> role != null && "CUSTOMER".equals(role.replace("ROLE_", "")));
        if (!customer) throw roleRequired();
    }

    // Recheck status and roles in the transaction, including when the session is still valid.
    public Account require(UUID id, String role) {
        User user = em.find(User.class, id);
        if (user == null) throw inactiveAccount();
        // Refresh even when OSIV already loaded the identity earlier in this request.
        // Read-only endpoints cannot acquire FOR SHARE locks in PostgreSQL read-only transactions.
        em.refresh(user, TransactionSynchronizationManager.isCurrentTransactionReadOnly()
                ? LockModeType.NONE : LockModeType.PESSIMISTIC_READ);
        if (!user.isActive()) throw inactiveAccount();

        UserAddress defaultAddress = addresses != null
                ? addresses.findFirstByUserIdAndDefaultAddressTrue(id).orElse(null)
                : null;
        String recipientName = defaultAddress != null ? defaultAddress.getRecipientName() : user.getRecipientName();
        String shippingPhone = defaultAddress != null ? defaultAddress.getPhone() : user.getPhone();
        String province = defaultAddress != null ? defaultAddress.getProvince() : user.getProvince();
        String district = defaultAddress != null ? defaultAddress.getDistrict() : user.getDistrict();
        String ward = defaultAddress != null ? defaultAddress.getWard() : user.getWard();
        String addressLine = defaultAddress != null ? defaultAddress.getAddressLine() : user.getAddressLine();

        Account account = new Account(
                id,
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getPhoneVerifiedAt() != null,
                user.getRoles().stream().map(value -> value.replace("ROLE_", "")).toList(),
                recipientName,
                shippingPhone,
                province,
                district,
                ward,
                addressLine
        );
        if (!account.roles().contains(role)) throw roleRequired();
        return account;
    }

    private static OrderException inactiveAccount() {
        return new OrderException(HttpStatus.UNAUTHORIZED, "ACCOUNT_INACTIVE", "Tài khoản không khả dụng.");
    }

    private static OrderException roleRequired() {
        return new OrderException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "Không có quyền thực hiện thao tác.");
    }
}
