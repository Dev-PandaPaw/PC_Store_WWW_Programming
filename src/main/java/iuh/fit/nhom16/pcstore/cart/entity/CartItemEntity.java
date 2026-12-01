package iuh.fit.nhom16.pcstore.cart.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "cart_items")
@Getter
@Setter
@NoArgsConstructor
public class CartItemEntity {

    @EmbeddedId
    private CartItemId id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("cartId")
    @JoinColumn(name = "cart_id", nullable = false)
    private CartEntity cart;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    public CartItemEntity(CartEntity cart, UUID productId, int quantity) {
        this.cart = cart;
        this.id = new CartItemId(cart.getId(), productId);
        this.quantity = quantity;
    }

    public UUID getProductId() {
        return id != null ? id.getProductId() : null;
    }
}
