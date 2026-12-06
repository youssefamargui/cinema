package fr.cineresa.reservations.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.contracts.kafka.SagaEvent;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventType;
import org.springframework.stereotype.Component;

@Component
public class SagaOutbox {
    private final OutboxRepository outboxRepository;
    private final SagaEventCodec eventCodec;

    public SagaOutbox(OutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.eventCodec = new SagaEventCodec(objectMapper);
    }

    public void enqueue(SagaEvent event) {
        outboxRepository.save(new OutboxEvent(event.eventId(), SagaEventType.topic(event.type()),
                SagaEventType.messageKey(event), eventCodec.write(event)));
    }
}
