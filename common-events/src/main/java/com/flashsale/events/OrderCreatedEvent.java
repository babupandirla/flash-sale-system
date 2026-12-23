package com.flashsale.events;

import java.time.Instant;
import java.util.List;

public record OrderCreatedEvent(
        String eventId,
        String orderId,
        String userId,
        List<OrderItemEvent> items,
        Instant occurredAt
) {
    public record OrderItemEvent(String productId, int quantity) {
    }
}
