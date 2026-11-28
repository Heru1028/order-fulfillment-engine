package com.herubey.fulfillment.dlt;

import com.herubey.fulfillment.events.DomainEvents.LiveStreamEvent;
import com.herubey.fulfillment.events.KafkaTopics;
import com.herubey.fulfillment.stream.EventStreamService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class DltConsumer {

    private final DeadLetterEventRepository repository;
    private final EventStreamService eventStreamService;

    @KafkaListener(
            topics = {
                    KafkaTopics.ORDERS_CREATED_DLT,
                    KafkaTopics.INVENTORY_EVENTS_DLT,
                    KafkaTopics.SHIPPING_EVENTS_DLT
            },
            groupId = "dlt-archiver-service"
    )
    @Transactional
    public void onDeadLetter(ConsumerRecord<String, String> record) {
        String dltTopic = record.topic();
        String originalTopic = extractHeader(record, KafkaHeaders.DLT_ORIGINAL_TOPIC)
                .orElse(dltTopic.endsWith(".dlt") ? dltTopic.substring(0, dltTopic.length() - 4) : dltTopic);
        String errorMessage = extractHeader(record, KafkaHeaders.DLT_EXCEPTION_MESSAGE)
                .orElse("Consumer processing failed after retries");

        if (errorMessage.length() > 990) {
            errorMessage = errorMessage.substring(0, 990);
        }

        DeadLetterEvent saved = repository.save(DeadLetterEvent.builder()
                .id(UUID.randomUUID())
                .originalTopic(originalTopic)
                .dltTopic(dltTopic)
                .eventKey(record.key())
                .payload(record.value())
                .errorMessage(errorMessage)
                .status("PENDING")
                .createdAt(Instant.now())
                .build());

        log.warn("Archived DLT event {} from {} (key={}): {}", saved.getId(), dltTopic, record.key(), errorMessage);

        eventStreamService.broadcast(new LiveStreamEvent(
                UUID.randomUUID().toString(),
                dltTopic,
                "DLT_CAPTURED",
                record.key() != null ? record.key() : saved.getId().toString(),
                "Event routed to DLT: " + errorMessage,
                "ERROR",
                Instant.now()
        ));
    }

    private java.util.Optional<String> extractHeader(ConsumerRecord<String, String> record, String headerKey) {
        Header header = record.headers().lastHeader(headerKey);
        if (header == null || header.value() == null) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new String(header.value(), StandardCharsets.UTF_8));
    }
}
