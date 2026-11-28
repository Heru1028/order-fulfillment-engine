package com.herubey.fulfillment.config;

import com.herubey.fulfillment.events.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    @Value("${app.kafka.retry.backoff-ms:500}")
    private long backoffMs;

    @Value("${app.kafka.retry.max-attempts:2}")
    private long maxAttempts;

    @Bean
    public NewTopic ordersCreatedTopic() {
        return TopicBuilder.name(KafkaTopics.ORDERS_CREATED).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic inventoryEventsTopic() {
        return TopicBuilder.name(KafkaTopics.INVENTORY_EVENTS).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic shippingEventsTopic() {
        return TopicBuilder.name(KafkaTopics.SHIPPING_EVENTS).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic ordersCreatedDltTopic() {
        return TopicBuilder.name(KafkaTopics.ORDERS_CREATED_DLT).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic inventoryEventsDltTopic() {
        return TopicBuilder.name(KafkaTopics.INVENTORY_EVENTS_DLT).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic shippingEventsDltTopic() {
        return TopicBuilder.name(KafkaTopics.SHIPPING_EVENTS_DLT).partitions(1).replicas(1).build();
    }

    @Bean
    public CommonErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + ".dlt", 0)
        );
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(
                recoverer,
                new FixedBackOff(backoffMs, maxAttempts)
        );
        errorHandler.addNotRetryableExceptions(IllegalArgumentException.class);
        return errorHandler;
    }
}
