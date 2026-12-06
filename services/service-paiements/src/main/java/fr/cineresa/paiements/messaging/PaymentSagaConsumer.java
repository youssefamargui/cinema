package fr.cineresa.paiements.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.contracts.kafka.SagaEvent;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventFactory;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.paiements.domain.CancelledPaymentReservation;
import fr.cineresa.paiements.domain.Payment;
import fr.cineresa.paiements.domain.PaymentMethod;
import fr.cineresa.paiements.domain.PaymentStatus;
import fr.cineresa.paiements.repository.CancelledPaymentReservationRepository;
import fr.cineresa.paiements.repository.PaymentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PaymentSagaConsumer {
    private static final String CONSUMER = "service-paiements";

    private final SagaEventCodec eventCodec;
    private final ProcessedEventRepository processedEventRepository;
    private final CancelledPaymentReservationRepository cancelledReservationRepository;
    private final PaymentRepository paymentRepository;
    private final SagaOutbox sagaOutbox;
    private final boolean forceDecline;

    public PaymentSagaConsumer(ObjectMapper objectMapper, ProcessedEventRepository processedEventRepository,
                               CancelledPaymentReservationRepository cancelledReservationRepository,
                               PaymentRepository paymentRepository, SagaOutbox sagaOutbox,
                               @Value("${cineresa.payment.force-decline:false}") boolean forceDecline) {
        this.eventCodec = new SagaEventCodec(objectMapper);
        this.processedEventRepository = processedEventRepository;
        this.cancelledReservationRepository = cancelledReservationRepository;
        this.paymentRepository = paymentRepository;
        this.sagaOutbox = sagaOutbox;
        this.forceDecline = forceDecline;
    }

    @KafkaListener(topics = "cineresa.payment-requested", groupId = CONSUMER)
    @Transactional
    public void paymentRequested(String payload) {
        SagaEvent event = eventCodec.read(payload);
        if (processedEventRepository.existsById(event.eventId())) {
            return;
        }
        Long reservationId = requiredReservationId(event);
        processedEventRepository.save(new ProcessedEvent(event.eventId(), CONSUMER));

        if (cancelledReservationRepository.existsById(reservationId)) {
            publishResult(event, SagaEventType.PAYMENT_FAILED, "RESERVATION_CANCELLED");
            return;
        }

        Payment payment = paymentRepository.findByReservationId(reservationId).orElse(null);
        if (payment == null) {
            if (event.montant() == null || event.moyen() == null) {
                throw new IllegalArgumentException("payment-requested lacks amount or method");
            }
            PaymentStatus status = forceDecline ? PaymentStatus.ECHOUE : PaymentStatus.ENCAISSE;
            payment = paymentRepository.saveAndFlush(new Payment(
                    reservationId, event.montant(), PaymentMethod.valueOf(event.moyen()), status));
        }

        publishResult(event, payment.getStatut() == PaymentStatus.ENCAISSE
                ? SagaEventType.PAYMENT_SUCCEEDED : SagaEventType.PAYMENT_FAILED,
                payment.getStatut().name());
    }

    @KafkaListener(topics = "cineresa.reservation-cancelled", groupId = CONSUMER)
    @Transactional
    public void reservationCancelled(String payload) {
        SagaEvent event = eventCodec.read(payload);
        if (processedEventRepository.existsById(event.eventId())) {
            return;
        }
        Long reservationId = requiredReservationId(event);
        processedEventRepository.save(new ProcessedEvent(event.eventId(), CONSUMER));
        cancelledReservationRepository.findById(reservationId)
                .orElseGet(() -> cancelledReservationRepository.save(
                        new CancelledPaymentReservation(reservationId)));

        Payment payment = paymentRepository.findByReservationId(reservationId).orElse(null);
        if (payment == null || payment.getStatut() != PaymentStatus.ENCAISSE) {
            return;
        }
        payment.refund();
        paymentRepository.save(payment);
        sagaOutbox.enqueue(SagaEventFactory.create(SagaEventType.PAYMENT_REFUNDED,
                reservationId, event.projectionId(), event.userId(), event.recipient(),
                event.nombrePlaces(), payment.getMontant(), payment.getMoyen().name(), null, event.motif()));
    }

    private void publishResult(SagaEvent event, String type, String reason) {
        sagaOutbox.enqueue(SagaEventFactory.create(type, event.reservationId(), event.projectionId(),
                event.userId(), event.recipient(), event.nombrePlaces(), event.montant(),
                event.moyen(), null, reason));
    }

    private Long requiredReservationId(SagaEvent event) {
        if (event.reservationId() == null) {
            throw new IllegalArgumentException(event.type() + " requires reservationId");
        }
        return event.reservationId();
    }
}
