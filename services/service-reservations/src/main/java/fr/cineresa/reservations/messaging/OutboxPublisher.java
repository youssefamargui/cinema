package fr.cineresa.reservations.messaging;

import org.apache.kafka.common.KafkaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@ConditionalOnProperty(name = "cineresa.kafka.outbox-enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {
    private static final Logger logger = LoggerFactory.getLogger(OutboxPublisher.class);
    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<Object, Object> kafkaTemplate;

    public OutboxPublisher(OutboxRepository outboxRepository, KafkaTemplate<Object, Object> kafkaTemplate) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelayString = "${cineresa.kafka.outbox-poll-ms:500}")
    @Transactional
    public void publishPending() {
        for (OutboxEvent event : outboxRepository.findTop100ByPublishedAtIsNullOrderByIdAsc()) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getMessageKey(), event.getPayload())
                        .get(10, TimeUnit.SECONDS);
                event.markPublished();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Kafka outbox publishing was interrupted", ex);
            } catch (ExecutionException | TimeoutException | KafkaException ex) {
                logger.error("Could not publish outbox event {} to {}",
                        event.getId(), event.getTopic(), ex);
                throw new IllegalStateException("Kafka outbox publishing failed", ex);
            }
        }
    }
}
