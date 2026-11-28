package com.herubey.fulfillment.dlt;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dead_letter_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeadLetterEvent {

    @Id
    private UUID id;

    @Column(name = "original_topic", nullable = false, length = 120)
    private String originalTopic;

    @Column(name = "dlt_topic", nullable = false, length = 140)
    private String dltTopic;

    @Column(name = "event_key", length = 120)
    private String eventKey;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "error_message", nullable = false, length = 1000)
    private String errorMessage;

    @Column(nullable = false, length = 24)
    private String status; // PENDING, REPLAYED, DISCARDED

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "replayed_at")
    private Instant replayedAt;
}
