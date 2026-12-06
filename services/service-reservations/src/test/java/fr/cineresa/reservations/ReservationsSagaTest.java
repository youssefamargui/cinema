package fr.cineresa.reservations;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventFactory;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.reservations.api.ReservationDtos;
import fr.cineresa.reservations.client.ProjectionClient;
import fr.cineresa.reservations.client.UserClient;
import fr.cineresa.reservations.domain.Reservation;
import fr.cineresa.reservations.domain.ReservationStatus;
import fr.cineresa.reservations.messaging.OutboxRepository;
import fr.cineresa.reservations.messaging.ProcessedEventRepository;
import fr.cineresa.reservations.repository.ReservationRepository;
import fr.cineresa.reservations.service.ReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest
class ReservationsSagaTest {
    @Autowired
    private ReservationService reservationService;
    @Autowired
    private ReservationRepository reservationRepository;
    @Autowired
    private OutboxRepository outboxRepository;
    @Autowired
    private ProcessedEventRepository processedEventRepository;
    @Autowired
    private ObjectMapper objectMapper;
    @MockBean
    private UserClient userClient;
    @MockBean
    private ProjectionClient projectionClient;

    @BeforeEach
    void resetState() {
        processedEventRepository.deleteAll();
        outboxRepository.deleteAll();
        reservationRepository.deleteAll();
        when(userClient.getUser(7L))
                .thenReturn(new ReservationDtos.UserInfo(7L, "Amal", "amal@example.com", "SPECTATEUR", true));
        when(projectionClient.getProjection(12L)).thenReturn(new ProjectionClient.ProjectionResponse(
                12L, 3L, "Salle 1", LocalDateTime.now().plusDays(2), new BigDecimal("12.00"),
                100, 100, "PROGRAMMEE"));
    }

    @Test
    void nominalSagaConfirmsOnceAndSameKeyReplaysTheReservation() {
        ReservationDtos.Response first = create("nominal");
        ReservationDtos.Response replay = create("nominal");
        assertThat(replay.id()).isEqualTo(first.id());
        assertThat(outboxCount(SagaEventType.RESERVATION_REQUESTED)).isEqualTo(1);

        process(SagaEventType.SEATS_RESERVED, first.id(), 12L, 2, "amal@example.com", null);
        assertThat(outboxCount(SagaEventType.PAYMENT_REQUESTED)).isEqualTo(1);

        var paymentSuccess = SagaEventFactory.create(SagaEventType.PAYMENT_SUCCEEDED,
                first.id(), 12L, 7L, "amal@example.com", 2, new BigDecimal("24.00"),
                "CARTE", null, null);
        reservationService.process(new SagaEventCodec(objectMapper).write(paymentSuccess));
        reservationService.process(new SagaEventCodec(objectMapper).write(paymentSuccess));

        Reservation confirmed = reservationRepository.findById(first.id()).orElseThrow();
        assertThat(confirmed.getStatut()).isEqualTo(ReservationStatus.CONFIRMEE);
        assertThat(confirmed.getCodeQR()).isNotBlank();
        assertThat(outboxCount(SagaEventType.RESERVATION_CONFIRMED)).isEqualTo(1);
    }

    @Test
    void insufficientSeatsCancelsWithoutRequestingPayment() {
        ReservationDtos.Response reservation = create("no-seats");
        process(SagaEventType.SEATS_REJECTED, reservation.id(), 12L, 2, "amal@example.com", "SEATS_UNAVAILABLE");

        assertThat(reservationRepository.findById(reservation.id()).orElseThrow().getStatut())
                .isEqualTo(ReservationStatus.ANNULEE);
        assertThat(outboxCount(SagaEventType.PAYMENT_REQUESTED)).isZero();
    }

    @Test
    void paymentFailureCancelsAndEmitsCompensation() {
        ReservationDtos.Response reservation = create("declined");
        process(SagaEventType.SEATS_RESERVED, reservation.id(), 12L, 2, "amal@example.com", null);
        process(SagaEventType.PAYMENT_FAILED, reservation.id(), 12L, 2, "amal@example.com", "ECHOUE");

        assertThat(reservationRepository.findById(reservation.id()).orElseThrow().getStatut())
                .isEqualTo(ReservationStatus.ANNULEE);
        assertThat(outboxCount(SagaEventType.RESERVATION_CANCELLED)).isEqualTo(1);
    }

    @Test
    void screeningCancellationCancelsAllItsReservations() {
        ReservationDtos.Response first = create("screening-1");
        ReservationDtos.Response second = create("screening-2");
        process(SagaEventType.SCREENING_CANCELLED, null, 12L, null, null, "SCREENING_CANCELLED");

        assertThat(reservationRepository.findById(first.id()).orElseThrow().getStatut())
                .isEqualTo(ReservationStatus.ANNULEE);
        assertThat(reservationRepository.findById(second.id()).orElseThrow().getStatut())
                .isEqualTo(ReservationStatus.ANNULEE);
        assertThat(outboxCount(SagaEventType.RESERVATION_CANCELLED)).isEqualTo(2);
    }

    @Test
    void latePaymentSuccessAfterCancellationEmitsCompensationAgain() {
        ReservationDtos.Response reservation = create("late-payment");
        reservationService.cancel(reservation.id());
        process(SagaEventType.PAYMENT_SUCCEEDED, reservation.id(), 12L, 2, "amal@example.com", null);

        assertThat(reservationRepository.findById(reservation.id()).orElseThrow().getStatut())
                .isEqualTo(ReservationStatus.ANNULEE);
        assertThat(outboxCount(SagaEventType.RESERVATION_CANCELLED)).isEqualTo(2);
    }

    @Test
    void refundEventMovesCancelledReservationToRefunded() {
        ReservationDtos.Response reservation = create("refund");
        reservationService.cancel(reservation.id());
        process(SagaEventType.PAYMENT_REFUNDED, reservation.id(), 12L, 2, "amal@example.com", null);

        assertThat(reservationRepository.findById(reservation.id()).orElseThrow().getStatut())
                .isEqualTo(ReservationStatus.REMBOURSEE);
    }

    private ReservationDtos.Response create(String key) {
        return reservationService.create(new ReservationDtos.CreateRequest(7L, 12L, 2), key);
    }

    private void process(String type, Long reservationId, Long projectionId, Integer seats,
                         String recipient, String reason) {
        var event = SagaEventFactory.create(type, reservationId, projectionId, 7L, recipient,
                seats, reservationId == null ? null : new BigDecimal("24.00"), null, null, reason);
        reservationService.process(new SagaEventCodec(objectMapper).write(event));
    }

    private long outboxCount(String type) {
        return outboxRepository.findAll().stream()
                .filter(event -> event.getTopic().equals(SagaEventType.topic(type)))
                .count();
    }
}
