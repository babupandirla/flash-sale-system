package com.flashsale.order.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flashsale.events.InventoryProcessedEvent;
import com.flashsale.order.dto.OrderResponse;
import com.flashsale.order.entity.Order;
import com.flashsale.order.repository.OrderRepository;
import com.flashsale.order.service.OrderResultAwaiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryResultConsumer {

    private final OrderRepository orderRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final OrderResultAwaiter orderResultAwaiter;

    @KafkaListener(topics = "inventory-events", groupId = "order-saga-group")
    @Transactional
    public void handleInventoryResult(String payload) throws Exception {
        InventoryProcessedEvent event = objectMapper.readValue(payload, InventoryProcessedEvent.class);

        orderRepository.findById(event.orderId()).ifPresent(order -> {
            if (!"PENDING".equals(order.getStatus())) {
                return;
            }

            if (event.reserved()) {
                order.setStatus("CONFIRMED");
                order.setReservationId(event.reservationId());
                order.setConfirmedAt(Instant.now());
                log.info("Order {} asynchronously CONFIRMED (reservationId={})",
                        order.getId(), event.reservationId());
            } else {
                order.setStatus("CANCELLED");
                order.setFailureReason(event.failureReason());
                event.items().forEach(i ->
                        redisTemplate.opsForValue().increment("stock:" + i.productId(), i.quantity()));
                log.warn("Order {} asynchronously CANCELLED (reason={})",
                        order.getId(), event.failureReason());
            }

            Order saved = orderRepository.saveAndFlush(order);

            // Wake up the waiting HTTP thread immediately!
            orderResultAwaiter.complete(OrderResponse.from(saved));
        });
    }
}
