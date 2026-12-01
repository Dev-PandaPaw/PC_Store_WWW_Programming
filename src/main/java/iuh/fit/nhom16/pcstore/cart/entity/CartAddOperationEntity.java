package iuh.fit.nhom16.pcstore.cart.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cart_add_operations")
@Getter
@NoArgsConstructor
public class CartAddOperationEntity {

    @EmbeddedId
    private CartAddOperationId id;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "quantity", nullable = false)
    private int quantity;


    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    public CartAddOperationEntity(UUID cartId, UUID operationId, UUID productId, int quantity) {
        this.id = new CartAddOperationId(cartId, operationId);
        this.productId = productId;
        this.quantity = quantity;

    }

    public UUID getOperationId() {
        return id != null ? id.getOperationId() : null;
    }
}
