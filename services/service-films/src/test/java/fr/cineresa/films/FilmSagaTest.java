package fr.cineresa.films;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventFactory;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.films.domain.Movie;
import fr.cineresa.films.domain.Projection;
import fr.cineresa.films.messaging.FilmSagaConsumer;
import fr.cineresa.films.messaging.OutboxRepository;
import fr.cineresa.films.messaging.ProcessedEventRepository;
import fr.cineresa.films.repository.CancelledReservationRepository;
import fr.cineresa.films.repository.MovieRepository;
import fr.cineresa.films.repository.ProjectionRepository;
import fr.cineresa.films.repository.SeatAllocationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class FilmSagaTest {
    @Autowired
    private FilmSagaConsumer filmSagaConsumer;
    @Autowired
    private MovieRepository movieRepository;
    @Autowired
    private ProjectionRepository projectionRepository;
    @Autowired
    private SeatAllocationRepository allocationRepository;
    @Autowired
    private CancelledReservationRepository cancelledReservationRepository;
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
        allocationRepository.deleteAll();
        cancelledReservationRepository.deleteAll();
        projectionRepository.deleteAll();
        movieRepository.deleteAll();
    }

    @Test
    void duplicateReservationEventConsumesSeatsOnlyOnce() {
        long projectionId = createProjection(5);
        String request = reservationRequested(10L, projectionId, 3);

        filmSagaConsumer.reservationRequested(request);
        filmSagaConsumer.reservationRequested(request);

        assertThat(projectionRepository.findById(projectionId).orElseThrow().getPlacesRestantes()).isEqualTo(2);
        assertThat(outboxCount(SagaEventType.SEATS_RESERVED)).isEqualTo(1);
    }

    @Test
    void insufficientSeatsAreRejectedWithoutNegativeInventory() {
        long projectionId = createProjection(5);
        filmSagaConsumer.reservationRequested(reservationRequested(11L, projectionId, 6));

        assertThat(projectionRepository.findById(projectionId).orElseThrow().getPlacesRestantes()).isEqualTo(5);
        assertThat(outboxCount(SagaEventType.SEATS_REJECTED)).isEqualTo(1);
    }

    @Test
    void cancellationBeforeReservationRequestPreventsLateSeatAllocation() {
        long projectionId = createProjection(5);
        filmSagaConsumer.reservationCancelled(event(SagaEventType.RESERVATION_CANCELLED, 12L, projectionId, 2));
        filmSagaConsumer.reservationRequested(reservationRequested(12L, projectionId, 2));

        assertThat(projectionRepository.findById(projectionId).orElseThrow().getPlacesRestantes()).isEqualTo(5);
        assertThat(allocationRepository.findById(12L)).isEmpty();
    }

    private long createProjection(int seats) {
        Movie movie = movieRepository.save(new Movie("Film saga", 100, "Drame", 12));
        Projection projection = projectionRepository.save(new Projection(movie, "Salle saga",
                LocalDateTime.now().plusDays(2), new BigDecimal("12.00"), seats));
        return projection.getId();
    }

    private String reservationRequested(long reservationId, long projectionId, int seats) {
        return encode(SagaEventFactory.create(SagaEventType.RESERVATION_REQUESTED,
                reservationId, projectionId, 7L, "amal@example.com", seats,
                new BigDecimal("12.00").multiply(BigDecimal.valueOf(seats)), null, null, null));
    }

    private String event(String type, long reservationId, long projectionId, int seats) {
        return encode(SagaEventFactory.create(type, reservationId, projectionId,
                7L, "amal@example.com", seats, new BigDecimal("24.00"), null, null, "CLIENT_REQUEST"));
    }

    private String encode(fr.cineresa.contracts.kafka.SagaEvent event) {
        return new SagaEventCodec(objectMapper).write(event);
    }

    private long outboxCount(String type) {
        return outboxRepository.findAll().stream()
                .filter(event -> event.getTopic().equals(SagaEventType.topic(type)))
                .count();
    }
}
