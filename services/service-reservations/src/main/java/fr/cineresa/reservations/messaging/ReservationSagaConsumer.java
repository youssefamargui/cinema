package fr.cineresa.reservations.messaging;

import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.reservations.service.ReservationService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ReservationSagaConsumer {
    private static final String CONSUMER = "service-reservations";
    private final ReservationService reservationService;

    public ReservationSagaConsumer(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @KafkaListener(topics = "cineresa.seats-reserved", groupId = CONSUMER)
    public void seatsReserved(String payload) {
        reservationService.process(payload);
    }

    @KafkaListener(topics = "cineresa.seats-rejected", groupId = CONSUMER)
    public void seatsRejected(String payload) {
        reservationService.process(payload);
    }

    @KafkaListener(topics = "cineresa.payment-succeeded", groupId = CONSUMER)
    public void paymentSucceeded(String payload) {
        reservationService.process(payload);
    }

    @KafkaListener(topics = "cineresa.payment-failed", groupId = CONSUMER)
    public void paymentFailed(String payload) {
        reservationService.process(payload);
    }

    @KafkaListener(topics = "cineresa.screening-cancelled", groupId = CONSUMER)
    public void screeningCancelled(String payload) {
        reservationService.process(payload);
    }

    @KafkaListener(topics = "cineresa.payment-refunded", groupId = CONSUMER)
    public void paymentRefunded(String payload) {
        reservationService.process(payload);
    }
}
