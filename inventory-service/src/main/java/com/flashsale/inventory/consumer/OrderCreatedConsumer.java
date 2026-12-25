package com.flashsale.inventory.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flashsale.events.InventoryProcessedEvent;
import com.flashsale.events.OrderCreatedEvent;
import com.flashsale.inventory.entity.ProcessedEvent;
import com.flashsale.inventory.repository.ProcessedEventRepository;
import com.flashsale.inventory.service.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderCreatedConsumer {

    private final ProcessedEventRepository processedEventRepository;
    private final InventoryService inventoryService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = "order-events", groupId = "inventory-group")
    @Transactional
    public void onOrderCreated(String payload) throws Exception {
        OrderCreatedEvent event = objectMapper.readValue(payload,
                OrderCreatedEvent.class);

        if (processedEventRepository.existsById(event.eventId())) {
            log.info("Duplicate event {} ignored in inventory-service",
                    event.eventId());
            return;
        }

        InventoryProcessedEvent reply;
        try {
            String reservationId = inventoryService.reserveStockForOrder(
                    event.orderId(), event.items());
            log.info("Locked warehouse stock ({}) for Order {}", reservationId,
                    event.orderId());

            reply = new InventoryProcessedEvent(
                    UUID.randomUUID()
                            .toString(),
                    event.orderId(),
                    true,
                    reservationId,
                    null,
                    event.items(),
                    Instant.now()
            );
        } catch (IllegalStateException ex) {
            // Business failure (e.g., warehouse stock mismatch) -> Trigger Saga Rollback!
            log.warn("Warehouse stock failed for Order {}: {}", event.orderId(),
                    ex.getMessage());
            reply = new InventoryProcessedEvent(
                    UUID.randomUUID()
                            .toString(),
                    event.orderId(),
                    false,
                    null,
                    ex.getMessage(),
                    event.items(),
                    Instant.now()
            );
        }

        processedEventRepository.save(
                new ProcessedEvent(event.eventId(), Instant.now()));
        kafkaTemplate.send("inventory-events", event.orderId(),
                        objectMapper.writeValueAsString(reply))
                .get();
    }

    @DltHandler
    public void handleDlt(String payload) {
        log.error(
                "CRITICAL: Message moved to Dead Letter Topic (order-events-dlt): {}",
                payload);
    }
}
