package com.herubey.fulfillment.idempotency;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final ProcessedEventRepository repository;

    @Transactional(readOnly = true)
    public boolean alreadyProcessed(String eventId, String consumerGroup) {
        return repository.existsById(new ProcessedEventId(eventId, consumerGroup));
    }

    @Transactional
    public void markProcessed(String eventId, String consumerGroup) {
        repository.save(ProcessedEvent.builder()
                .eventId(eventId)
                .consumerGroup(consumerGroup)
                .processedAt(Instant.now())
                .build());
    }
}
