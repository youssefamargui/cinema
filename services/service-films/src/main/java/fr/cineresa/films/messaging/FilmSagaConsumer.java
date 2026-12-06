package fr.cineresa.films.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.contracts.kafka.SagaEvent;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventFactory;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.films.service.ProjectionInventoryService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class FilmSagaConsumer {
    private static final String CONSUMER = "service-films";
    private final SagaEventCodec eventCodec;
    private final ProcessedEventRepository processedEventRepository;
    private final ProjectionInventoryService inventoryService;
    private final SagaOutbox sagaOutbox;

    public FilmSagaConsumer(ObjectMapper objectMapper, ProcessedEventRepository processedEventRepository,
                            ProjectionInventoryService inventoryService, SagaOutbox sagaOutbox) {
        this.eventCodec = new SagaEventCodec(objectMapper);
        this.processedEventRepository = processedEventRepository;
        this.inventoryService = inventoryService;
        this.sagaOutbox = sagaOutbox;
    }

    @KafkaListener(topics = "cineresa.reservation-requested", groupId = CONSUMER)
    @Transactional
    public void reservationRequested(String payload) {
        SagaEvent event = eventCodec.read(payload);
        if (processedEventRepository.existsById(event.eventId())) {
            return;
        }

        processedEventRepository.save(new ProcessedEvent(event.eventId(), CONSUMER));
        if (event.reservationId() == null || event.projectionId() == null
                || event.nombrePlaces() == null || event.montant() == null) {
            throw new IllegalArgumentException("reservation-requested lacks required fields");
        }
        boolean reserved = inventoryService.reserve(
                event.reservationId(), event.projectionId(), event.nombrePlaces());
        sagaOutbox.enqueue(SagaEventFactory.create(
                reserved ? SagaEventType.SEATS_RESERVED : SagaEventType.SEATS_REJECTED,
                event.reservationId(), event.projectionId(), event.userId(), event.recipient(),
                event.nombrePlaces(), event.montant(), null, null,
                reserved ? null : "SEATS_UNAVAILABLE"));
    }

    @KafkaListener(topics = "cineresa.reservation-cancelled", groupId = CONSUMER)
    @Transactional
    public void reservationCancelled(String payload) {
        SagaEvent event = eventCodec.read(payload);
        if (processedEventRepository.existsById(event.eventId())) {
            return;
        }
        processedEventRepository.save(new ProcessedEvent(event.eventId(), CONSUMER));
        if (event.reservationId() == null) {
            throw new IllegalArgumentException("reservation-cancelled requires reservationId");
        }
        inventoryService.release(event.reservationId());
    }
}
