package iuh.fit.nhom16.pcstore.cart.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "carts")
@Getter
@Setter
@NoArgsConstructor
public class CartEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @Column(name = "version", nullable = false)
    private long version = 0L;

    @Column(name = "custom_pc_packs", columnDefinition = "text", nullable = false)
    private String customPcPacks = "{}";

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @OneToMany(mappedBy = "cart",
            cascade = CascadeType.ALL,
            orphanRemoval = true,
            fetch = FetchType.LAZY)
    @OrderBy("id.productId ASC")
    private List<CartItemEntity> items = new ArrayList<>();

    public CartEntity(UUID id, UUID userId) {
        this.id = id;
        this.userId = userId;
    }

    // dong bo danh sach san pham trong gio hang
    public void syncItems(Map<UUID, Integer> quantities) {
        // xoa nhung phan hien khong con trong gio hang
        items.removeIf(item -> !quantities.containsKey(item.getProductId()));
        Map<UUID, CartItemEntity> existing = new LinkedHashMap<>();

        // them cac sp ben gio hang cu vao gio hang moi
        for (CartItemEntity item : items) {
            existing.put(item.getProductId(), item);
        }

        // neu thay doi so luong thi cap nhat lai
        for (Map.Entry<UUID, Integer> entry : quantities.entrySet()) {
            CartItemEntity current = existing.get(entry.getKey());
            if (current != null) {
                if (current.getQuantity() != entry.getValue()) {
                    current.setQuantity(entry.getValue());
                }

                // khong thay doi so luong thi them dong moi vao gio hang
            } else {
                items.add(new CartItemEntity(this, entry.getKey(), entry.getValue()));
            }
        }
    }
}
