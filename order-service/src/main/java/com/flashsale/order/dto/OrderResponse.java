package com.flashsale.order.dto;

import com.flashsale.order.entity.Order;

import java.time.Instant;

public record OrderResponse(String orderId, String status, String reservationId,
                            String failureReason, String pollUrl,
                            Instant createdAt, Instant confirmedAt) {
    public static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getStatus(),
                order.getReservationId(), order.getFailureReason(),
                "/api/orders/" + order.getId(), order.getCreatedAt(),
                order.getConfirmedAt());
    }
}
