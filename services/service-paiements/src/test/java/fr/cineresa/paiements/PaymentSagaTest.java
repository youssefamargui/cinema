package fr.cineresa.paiements;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventFactory;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.paiements.domain.PaymentStatus;
import fr.cineresa.paiements.messaging.OutboxRepository;
import fr.cineresa.paiements.messaging.PaymentSagaConsumer;
import fr.cineresa.paiements.messaging.ProcessedEventRepository;
import fr.cineresa.paiements.repository.CancelledPaymentReservationRepository;
import fr.cineresa.paiements.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class PaymentSagaTest {
    @Autowired
    private PaymentSagaConsumer paymentSagaConsumer;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private CancelledPaymentReservationRepository cancelledReservationRepository;
    @Autowired
    private ProcessedEventRepository processedEventRepository;
    @Autowired
    private OutboxRepository outboxRepository;
    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void resetState() {
        processedEventRepository.deleteAll();
        outboxRepository.deleteAll();
        paymentRepository.deleteAll();
        cancelledReservationRepository.deleteAll();
    }

    @Test
    void duplicatePaymentRequestCreatesOneChargeAndCancellationRefundsOnce() {
        String request = event(SagaEventType.PAYMENT_REQUESTED, 42L);
        paymentSagaConsumer.paymentRequested(request);
        paymentSagaConsumer.paymentRequested(request);

        assertThat(paymentRepository.findByReservationId(42L).orElseThrow().getStatut())
                .isEqualTo(PaymentStatus.ENCAISSE);
        assertThat(outboxCount(SagaEventType.PAYMENT_SUCCEEDED)).isEqualTo(1);

        String cancellation = event(SagaEventType.RESERVATION_CANCELLED, 42L);
        paymentSagaConsumer.reservationCancelled(cancellation);
        paymentSagaConsumer.reservationCancelled(cancellation);

        assertThat(paymentRepository.findByReservationId(42L).orElseThrow().getStatut())
                .isEqualTo(PaymentStatus.REMBOURSE);
        assertThat(outboxCount(SagaEventType.PAYMENT_REFUNDED)).isEqualTo(1);
    }

    @Test
    void cancellationArrivingBeforePaymentRequestPreventsTheCharge() {
        paymentSagaConsumer.reservationCancelled(event(SagaEventType.RESERVATION_CANCELLED, 84L));
        paymentSagaConsumer.paymentRequested(event(SagaEventType.PAYMENT_REQUESTED, 84L));

        assertThat(paymentRepository.findByReservationId(84L)).isEmpty();
        assertThat(outboxCount(SagaEventType.PAYMENT_FAILED)).isEqualTo(1);
        assertThat(outboxCount(SagaEventType.PAYMENT_REFUNDED)).isZero();
    }

    private String event(String type, long reservationId) {
        var event = SagaEventFactory.create(type, reservationId, 12L, 7L, "amal@example.com",
                2, new BigDecimal("24.00"), "CARTE", null, null);
        return new SagaEventCodec(objectMapper).write(event);
    }

    private long outboxCount(String type) {
        return outboxRepository.findAll().stream()
                .filter(event -> event.getTopic().equals(SagaEventType.topic(type)))
                .count();
    }
}
