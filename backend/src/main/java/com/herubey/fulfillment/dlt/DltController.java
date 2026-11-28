package com.herubey.fulfillment.dlt;

import com.herubey.fulfillment.events.DomainEvents.LiveStreamEvent;
import com.herubey.fulfillment.stream.EventStreamService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/dlt")
@RequiredArgsConstructor
public class DltController {

    private final DeadLetterEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final EventStreamService eventStreamService;

    @GetMapping
    public List<DeadLetterEvent> list() {
        return repository.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping("/{id}/replay")
    @Transactional
    public DeadLetterEvent replay(@PathVariable UUID id) throws Exception {
        DeadLetterEvent event = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Dead letter event not found: " + id));
        if (!"PENDING".equals(event.getStatus())) {
            throw new IllegalStateException("Only PENDING DLT events can be replayed");
        }

        kafkaTemplate.send(event.getOriginalTopic(), event.getEventKey(), event.getPayload())
                .get(5, TimeUnit.SECONDS);

        event.setStatus("REPLAYED");
        event.setReplayedAt(Instant.now());
        DeadLetterEvent saved = repository.save(event);

        eventStreamService.broadcast(new LiveStreamEvent(
                UUID.randomUUID().toString(),
                event.getOriginalTopic(),
                "DLT_REPLAYED",
                event.getEventKey() != null ? event.getEventKey() : id.toString(),
                "Replayed dead-letter event back to " + event.getOriginalTopic(),
                "INFO",
                Instant.now()
        ));
        return saved;
    }

    @PostMapping("/{id}/discard")
    @Transactional
    public DeadLetterEvent discard(@PathVariable UUID id) {
        DeadLetterEvent event = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Dead letter event not found: " + id));
        event.setStatus("DISCARDED");
        return repository.save(event);
    }
}
