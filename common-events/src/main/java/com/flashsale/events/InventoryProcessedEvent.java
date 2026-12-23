package com.flashsale.events;

import java.time.Instant;
import java.util.List;

public record InventoryProcessedEvent(
        String eventId,
        String orderId,
        boolean reserved,          // true = CONFIRMED, false = CANCELLED
        String reservationId,      // Populated if reserved == true
        String failureReason,      // Populated if reserved == false
        List<OrderCreatedEvent.OrderItemEvent> items,// Needed to compensate Redis if failed
        Instant occurredAt
) {}
