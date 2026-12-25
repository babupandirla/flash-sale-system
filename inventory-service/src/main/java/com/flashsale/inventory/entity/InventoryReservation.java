package com.flashsale.inventory.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "inventory_reservations", indexes = {
        @Index(name = "idx_order_id", columnList = "orderId")
})
@Getter
@Setter
@NoArgsConstructor
public class InventoryReservation {

    @Id
    @Column(length = 64)
    private String reservationId; // e.g., RES-A1B2C3D4

    @Column(nullable = false, unique = true, length = 64)
    private String orderId;

    @Column(nullable = false, length = 20)
    private String status; // RESERVED, RELEASED, FULFILLED

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
