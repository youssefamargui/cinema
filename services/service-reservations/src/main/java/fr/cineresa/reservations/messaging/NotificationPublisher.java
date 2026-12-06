package fr.cineresa.reservations.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.reservations.domain.Reservation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class NotificationPublisher {
    private static final Logger logger = LoggerFactory.getLogger(NotificationPublisher.class);
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public NotificationPublisher(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    public void reservationConfirmed(Reservation reservation) {
        publish("reservation.confirmed", reservation, "RESERVATION_CONFIRMED");
    }

    public void reservationCancelled(Reservation reservation) {
        publish("reservation.cancelled", reservation, "RESERVATION_CANCELLED");
    }

    public void paymentRefunded(Reservation reservation) {
        publish("payment.refunded", reservation, "PAYMENT_REFUNDED");
    }

    private void publish(String routingKey, Reservation reservation, String eventType) {
        NotificationEvent event = new NotificationEvent(
                UUID.randomUUID(),
                eventType,
                reservation.getId(),
                reservation.getUserEmail(),
                reservation.getNombrePlaces(),
                reservation.getMontant(),
                reservation.getCodeQR(),
                LocalDateTime.now());
        try {
            rabbitTemplate.convertAndSend(NotificationRabbitConfiguration.EXCHANGE,
                    routingKey, objectMapper.writeValueAsString(event));
        } catch (JsonProcessingException | AmqpException ex) {
            logger.error("Could not publish notification event {} for reservation {}",
                    event.eventId(), event.reservationId(), ex);
        }
    }
}
