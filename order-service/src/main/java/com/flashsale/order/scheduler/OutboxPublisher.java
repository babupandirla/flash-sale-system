/*
package com.flashsale.order.scheduler;

import com.flashsale.order.entity.OutboxEvent;
import com.flashsale.order.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    private static final String TOPIC = "order-events";

    @Scheduled(fixedDelay = 1000)
    public void publishPendingEvents() {
        List<OutboxEvent> pendingEvents = outboxRepository.findTop50ByPublishedFalseOrderByCreatedAtAsc();

        for (OutboxEvent event : pendingEvents) {
            try {
                // .get() waits synchronously for Kafka broker ACK so we never mark published=true prematurely
                kafkaTemplate.send(TOPIC, event.getAggregateId(), event.getPayload()).get();
                event.setPublished(true);
                outboxRepository.save(event);
                log.info("Published OutboxEvent {} to Kafka topic {}", event.getId(), TOPIC);
            } catch (Exception e) {
                log.error("Failed to publish OutboxEvent {}, will retry next tick", event.getId(), e);
                break; // Stop batch to preserve strict event ordering
            }
        }
    }
}
*/
