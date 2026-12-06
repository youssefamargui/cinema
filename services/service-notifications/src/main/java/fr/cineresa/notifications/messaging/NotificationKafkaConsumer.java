package fr.cineresa.notifications.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.contracts.kafka.SagaEvent;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.notifications.service.NotificationMailService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class NotificationKafkaConsumer {
    private static final String CONSUMER = "service-notifications";
    private final SagaEventCodec eventCodec;
    private final ProcessedEventRepository processedEventRepository;
    private final NotificationMailService mailService;

    public NotificationKafkaConsumer(ObjectMapper objectMapper,
                                     ProcessedEventRepository processedEventRepository,
                                     NotificationMailService mailService) {
        this.eventCodec = new SagaEventCodec(objectMapper);
        this.processedEventRepository = processedEventRepository;
        this.mailService = mailService;
    }

    @KafkaListener(topics = {
            "cineresa.reservation-confirmed",
            "cineresa.reservation-cancelled",
            "cineresa.payment-refunded"
    }, groupId = CONSUMER)
    @Transactional
    public void consume(String payload) {
        SagaEvent event = eventCodec.read(payload);
        if (!isNotification(event.type())) {
            return;
        }
        if (processedEventRepository.existsById(event.eventId())) {
            return;
        }

        mailService.send(event);
        processedEventRepository.save(new ProcessedEvent(event.eventId(), CONSUMER));
    }

    private boolean isNotification(String type) {
        return SagaEventType.RESERVATION_CONFIRMED.equals(type)
                || SagaEventType.RESERVATION_CANCELLED.equals(type)
                || SagaEventType.PAYMENT_REFUNDED.equals(type);
    }
}
