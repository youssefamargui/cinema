package fr.cineresa.paiements;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventFactory;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.paiements.domain.PaymentStatus;
import fr.cineresa.paiements.messaging.OutboxRepository;
import fr.cineresa.paiements.messaging.PaymentSagaConsumer;
import fr.cineresa.paiements.messaging.ProcessedEventRepository;
import fr.cineresa.paiements.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "cineresa.payment.force-decline=true")
class PaymentDeclineSagaTest {
    @Autowired
    private PaymentSagaConsumer paymentSagaConsumer;
    @Autowired
    private PaymentRepository paymentRepository;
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
    }

    @Test
    void declinedPaymentPersistsFailureAndPublishesCompensationEvent() {
        var event = SagaEventFactory.create(SagaEventType.PAYMENT_REQUESTED,
                91L, 12L, 7L, "amal@example.com", 2,
                new BigDecimal("24.00"), "CARTE", null, null);

        paymentSagaConsumer.paymentRequested(new SagaEventCodec(objectMapper).write(event));

        assertThat(paymentRepository.findByReservationId(91L).orElseThrow().getStatut())
                .isEqualTo(PaymentStatus.ECHOUE);
        assertThat(outboxRepository.findAll())
                .anySatisfy(outbox -> assertThat(outbox.getTopic())
                        .isEqualTo(SagaEventType.topic(SagaEventType.PAYMENT_FAILED)));
    }
}
