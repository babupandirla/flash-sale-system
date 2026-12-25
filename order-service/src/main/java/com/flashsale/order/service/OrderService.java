package com.flashsale.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flashsale.events.OrderCreatedEvent;
import com.flashsale.order.dto.CreateOrderRequest;
import com.flashsale.order.entity.Order;
import com.flashsale.order.entity.OutboxEvent;
import com.flashsale.order.repository.OrderRepository;
import com.flashsale.order.repository.OutboxRepository;
import io.micrometer.tracing.Tracer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final DefaultRedisScript<Long> RESERVE_STOCK_SCRIPT = new DefaultRedisScript<>(
            """
                    for i = 1, #KEYS do
                        local current = tonumber(redis.call('GET', KEYS[i]) or '-1')
                        local needed = tonumber(ARGV[i])
                        if current < needed then
                            return 0
                        end
                    end
                    for i = 1, #KEYS do
                        redis.call('DECRBY', KEYS[i], tonumber(ARGV[i]))
                    end
                    return 1
                    """,
            Long.class
    );
    private final OrderRepository orderRepository;
    private final OutboxRepository outboxRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Tracer tracer;

    @Transactional
    public Order createOrder(String idempotencyKey, CreateOrderRequest request) {
        Optional<Order> existing = orderRepository.findByIdempotencyKey(
                idempotencyKey);
        if (existing.isPresent()) {
            return existing.get();
        }

        // Sort items by productId to guarantee deterministic key ordering
        List<CreateOrderRequest.OrderItemRequest> sortedItems = request.items()
                .stream()
                .sorted(Comparator.comparing(
                        CreateOrderRequest.OrderItemRequest::productId))
                .toList();

        List<String> keys = sortedItems.stream()
                .map(i -> "stock:" + i.productId())
                .toList();
        String[] args = sortedItems.stream()
                .map(i -> String.valueOf(i.quantity()))
                .toArray(String[]::new);

        // 1. Atomic multi-product stock reservation in Redis
        Long reserved = redisTemplate.execute(RESERVE_STOCK_SCRIPT, keys,
                (Object[]) args);
        if (reserved == null || reserved == 0L) {
            throw new IllegalStateException(
                    "One or more items are out of stock");
        }

        try {
            // 2. Save Order + OrderItems aggregate
            Order order = new Order();
            order.setIdempotencyKey(idempotencyKey);
            order.setUserId(request.userId());
            order.setStatus("PENDING");
            sortedItems.forEach(item -> order.addItem(item.productId(), item.quantity()));
            Order savedOrder = orderRepository.saveAndFlush(order);

            // 3. Save OutboxEvent in the same ACID transaction
            List<OrderCreatedEvent.OrderItemEvent> eventItems = sortedItems.stream()
                    .map(i -> new OrderCreatedEvent.OrderItemEvent(
                            i.productId(), i.quantity()))
                    .toList();

            OrderCreatedEvent eventPayload = new OrderCreatedEvent(
                    UUID.randomUUID()
                            .toString(),
                    order.getId(),
                    order.getUserId(),
                    eventItems,
                    Instant.now()
            );

            OutboxEvent outbox = new OutboxEvent();
            outbox.setAggregateType("ORDER");
            outbox.setAggregateId(order.getId());
            outbox.setEventType("OrderCreated");
            String traceparent = null;
            if (tracer.currentSpan() != null) {
                var ctx = tracer.currentSpan().context();
                traceparent = String.format("00-%s-%s-01", ctx.traceId(), ctx.spanId());
            }
            outbox.setTraceparent(traceparent);
            outbox.setPayload(objectMapper.writeValueAsString(eventPayload));
            outboxRepository.save(outbox);

            log.info("Order {} created (PENDING) with {} items", order.getId(),
                    sortedItems.size());
            return order;

        } catch (DataIntegrityViolationException e) {
            compensateRedisStock(sortedItems);
            return orderRepository.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> new RuntimeException(
                            "Idempotency lookup failed", e));
        } catch (Exception e) {
            compensateRedisStock(sortedItems);
            throw new RuntimeException("Order creation failed", e);
        }
    }

    public void compensateRedisStock(List<CreateOrderRequest.OrderItemRequest> items) {
        items.forEach(i -> redisTemplate.opsForValue()
                .increment("stock:" + i.productId(), i.quantity()));
    }
}
