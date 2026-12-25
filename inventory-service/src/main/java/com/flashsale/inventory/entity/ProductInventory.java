package com.flashsale.inventory.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "product_inventory")
@Getter
@Setter
@NoArgsConstructor
public class ProductInventory {

    @Id
    @Column(length = 64)
    private String productId;

    @Column(nullable = false)
    private int availableQuantity; // Sellable units on the shelf

    @Column(nullable = false)
    private int reservedQuantity;  // Units locked by active orders

    @Version
    private Long version;        // Optimistic locking guard

    public ProductInventory(String productId, int availableQuantity) {
        this.productId = productId;
        this.availableQuantity = availableQuantity;
        this.reservedQuantity = 0;
    }
}
