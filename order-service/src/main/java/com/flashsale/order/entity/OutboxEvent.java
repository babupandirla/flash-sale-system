package com.flashsale.order.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;

@Entity
@Table(name = "outbox_events", indexes = {
        @Index(name = "idx_published_created", columnList = "published, createdAt")
})
@Getter @Setter @NoArgsConstructor
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String aggregateType; // "ORDER"

    @Column(nullable = false)
    private String aggregateId;   // orderId

    @Column(nullable = false)
    private String eventType;     // "OrderCreated"

    @Column(columnDefinition = "TEXT", nullable = false)
    private String payload;       // Serialized OrderCreatedEvent JSON

    @Column(nullable = false)
    private boolean published = false;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(length = 128)
    private String traceparent; // Stores W3C traceparent header (e.g., 00-<traceId>-<spanId>-01)

}
