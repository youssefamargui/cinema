package fr.cineresa.reservations.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import fr.cineresa.contracts.kafka.SagaEvent;
import fr.cineresa.contracts.kafka.SagaEventCodec;
import fr.cineresa.contracts.kafka.SagaEventFactory;
import fr.cineresa.contracts.kafka.SagaEventType;
import fr.cineresa.reservations.api.ReservationDtos;
import fr.cineresa.reservations.client.ProjectionClient;
import fr.cineresa.reservations.client.UserClient;
import fr.cineresa.reservations.domain.Reservation;
import fr.cineresa.reservations.domain.ReservationStatus;
import fr.cineresa.reservations.messaging.ProcessedEvent;
import fr.cineresa.reservations.messaging.ProcessedEventRepository;
import fr.cineresa.reservations.messaging.SagaOutbox;
import fr.cineresa.reservations.repository.ReservationRepository;
import fr.cineresa.reservations.web.ConflictException;
import fr.cineresa.reservations.web.ForbiddenException;
import fr.cineresa.reservations.web.NotFoundException;
import fr.cineresa.reservations.web.ServiceUnavailableException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ReservationService {
    private static final String CONSUMER = "service-reservations";

    private final ReservationRepository reservationRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final UserClient userClient;
    private final ProjectionClient projectionClient;
    private final SagaOutbox sagaOutbox;
    private final SagaEventCodec eventCodec;

    public ReservationService(ReservationRepository reservationRepository,
                              ProcessedEventRepository processedEventRepository,
                              UserClient userClient, ProjectionClient projectionClient,
                              SagaOutbox sagaOutbox, ObjectMapper objectMapper) {
        this.reservationRepository = reservationRepository;
        this.processedEventRepository = processedEventRepository;
        this.userClient = userClient;
        this.projectionClient = projectionClient;
        this.sagaOutbox = sagaOutbox;
        this.eventCodec = new SagaEventCodec(objectMapper);
    }

    @Transactional
    public ReservationDtos.Response create(ReservationDtos.CreateRequest request, String idempotencyKey) {
        Reservation existing = reservationRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing != null) {
            return replay(existing, request);
        }

        ReservationDtos.UserInfo user = getUser(request.userId());
        if (!user.actif()) {
            throw new ForbiddenException("USER_INACTIVE", "L'utilisateur est désactivé");
        }

        ProjectionClient.ProjectionResponse projection = getProjection(request.projectionId());
        if (!"PROGRAMMEE".equals(projection.statut())
                || !projection.dateHeure().isAfter(LocalDateTime.now())) {
            throw new ConflictException("PROJECTION_CLOSED", "La séance n'est pas ouverte à la réservation");
        }

        BigDecimal amount = projection.tarifUnitaire().multiply(BigDecimal.valueOf(request.nombrePlaces()));
        Reservation reservation;
        try {
            reservation = reservationRepository.saveAndFlush(new Reservation(
                    request.userId(), user.email(), request.projectionId(), request.nombrePlaces(),
                    amount, idempotencyKey));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("IDEMPOTENCY_KEY_REUSED",
                    "Cette clé d'idempotence a déjà été utilisée");
        }

        sagaOutbox.enqueue(SagaEventFactory.create(SagaEventType.RESERVATION_REQUESTED,
                reservation.getId(), reservation.getProjectionId(), reservation.getUserId(),
                reservation.getUserEmail(), reservation.getNombrePlaces(), reservation.getMontant(),
                null, null, null));
        return toResponse(reservation);
    }

    @Transactional
    public ReservationDtos.Response cancel(Long id) {
        Reservation reservation = requireReservation(id);
        if (reservation.getStatut() == ReservationStatus.REMBOURSEE
                || reservation.getStatut() == ReservationStatus.ANNULEE) {
            return toResponse(reservation);
        }
        reservation.cancel();
        reservationRepository.save(reservation);
        enqueueCancellation(reservation, "CLIENT_REQUEST");
        return toResponse(reservation);
    }

    @Transactional(readOnly = true)
    public ReservationDtos.Response findById(Long id) {
        return toResponse(requireReservation(id));
    }

    @Transactional(readOnly = true)
    public List<ReservationDtos.Response> findAll(Long userId) {
        List<Reservation> reservations = userId == null
                ? reservationRepository.findAll()
                : reservationRepository.findAllByUserIdOrderById(userId);
        return reservations.stream().map(this::toResponse).toList();
    }

    @Transactional
    public void process(String payload) {
        SagaEvent event = eventCodec.read(payload);
        if (processedEventRepository.existsById(event.eventId())) {
            return;
        }
        processedEventRepository.save(new ProcessedEvent(event.eventId(), CONSUMER));

        switch (event.type()) {
            case SagaEventType.SEATS_RESERVED -> seatsReserved(event);
            case SagaEventType.SEATS_REJECTED -> seatsRejected(event);
            case SagaEventType.PAYMENT_SUCCEEDED -> paymentSucceeded(event);
            case SagaEventType.PAYMENT_FAILED -> paymentFailed(event);
            case SagaEventType.SCREENING_CANCELLED -> screeningCancelled(event);
            case SagaEventType.PAYMENT_REFUNDED -> paymentRefunded(event);
            default -> throw new IllegalArgumentException("Unsupported reservation event: " + event.type());
        }
    }

    private void seatsReserved(SagaEvent event) {
        Reservation reservation = requireReservation(requiredReservationId(event));
        if (reservation.getStatut() != ReservationStatus.EN_ATTENTE_PAIEMENT) {
            return;
        }
        sagaOutbox.enqueue(SagaEventFactory.create(SagaEventType.PAYMENT_REQUESTED,
                reservation.getId(), reservation.getProjectionId(), reservation.getUserId(),
                reservation.getUserEmail(), reservation.getNombrePlaces(), reservation.getMontant(),
                "CARTE", null, null));
    }

    private void seatsRejected(SagaEvent event) {
        Reservation reservation = requireReservation(requiredReservationId(event));
        if (reservation.getStatut() == ReservationStatus.EN_ATTENTE_PAIEMENT) {
            reservation.cancel();
            reservationRepository.save(reservation);
        }
    }

    private void paymentSucceeded(SagaEvent event) {
        Reservation reservation = requireReservation(requiredReservationId(event));
        if (reservation.getStatut() == ReservationStatus.ANNULEE
                || reservation.getStatut() == ReservationStatus.REMBOURSEE) {
            enqueueCancellation(reservation, "LATE_PAYMENT_SUCCESS");
            return;
        }
        if (reservation.getStatut() != ReservationStatus.EN_ATTENTE_PAIEMENT) {
            return;
        }

        String qrCode = "CR-" + reservation.getId() + "-" + UUID.randomUUID().toString().substring(0, 8);
        reservation.confirm(null, qrCode);
        reservationRepository.save(reservation);
        sagaOutbox.enqueue(SagaEventFactory.create(SagaEventType.RESERVATION_CONFIRMED,
                reservation.getId(), reservation.getProjectionId(), reservation.getUserId(),
                reservation.getUserEmail(), reservation.getNombrePlaces(), reservation.getMontant(),
                event.moyen(), reservation.getCodeQR(), null));
    }

    private void paymentFailed(SagaEvent event) {
        Reservation reservation = requireReservation(requiredReservationId(event));
        if (reservation.getStatut() != ReservationStatus.EN_ATTENTE_PAIEMENT) {
            return;
        }
        reservation.cancel();
        reservationRepository.save(reservation);
        enqueueCancellation(reservation, "PAYMENT_FAILED");
    }

    private void screeningCancelled(SagaEvent event) {
        if (event.projectionId() == null) {
            throw new IllegalArgumentException("screening-cancelled requires projectionId");
        }
        for (Reservation reservation : reservationRepository.findAllByProjectionIdOrderById(event.projectionId())) {
            if (reservation.getStatut() == ReservationStatus.ANNULEE
                    || reservation.getStatut() == ReservationStatus.REMBOURSEE) {
                continue;
            }
            reservation.cancel();
            reservationRepository.save(reservation);
            enqueueCancellation(reservation, "SCREENING_CANCELLED");
        }
    }

    private void paymentRefunded(SagaEvent event) {
        Reservation reservation = requireReservation(requiredReservationId(event));
        if (reservation.getStatut() == ReservationStatus.ANNULEE) {
            reservation.markRefunded();
            reservationRepository.save(reservation);
        }
    }

    private void enqueueCancellation(Reservation reservation, String reason) {
        sagaOutbox.enqueue(SagaEventFactory.create(SagaEventType.RESERVATION_CANCELLED,
                reservation.getId(), reservation.getProjectionId(), reservation.getUserId(),
                reservation.getUserEmail(), reservation.getNombrePlaces(), reservation.getMontant(),
                null, null, reason));
    }

    private ReservationDtos.UserInfo getUser(Long id) {
        try {
            return userClient.getUser(id);
        } catch (FeignException.NotFound ex) {
            throw new NotFoundException("USER_NOT_FOUND", "Utilisateur introuvable : " + id);
        } catch (FeignException ex) {
            throw new ServiceUnavailableException(
                    "Impossible de vérifier l'utilisateur auprès de service-utilisateurs");
        }
    }

    private ProjectionClient.ProjectionResponse getProjection(Long id) {
        try {
            return projectionClient.getProjection(id);
        } catch (FeignException.NotFound ex) {
            throw new NotFoundException("PROJECTION_NOT_FOUND", "Séance introuvable : " + id);
        } catch (FeignException ex) {
            throw new ServiceUnavailableException("Impossible de récupérer la séance auprès de service-films");
        }
    }

    private Long requiredReservationId(SagaEvent event) {
        if (event.reservationId() == null) {
            throw new IllegalArgumentException(event.type() + " requires reservationId");
        }
        return event.reservationId();
    }

    private Reservation requireReservation(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("RESERVATION_NOT_FOUND", "Réservation introuvable : " + id));
    }

    private ReservationDtos.Response replay(Reservation reservation, ReservationDtos.CreateRequest request) {
        if (!reservation.getUserId().equals(request.userId())
                || !reservation.getProjectionId().equals(request.projectionId())
                || reservation.getNombrePlaces() != request.nombrePlaces()) {
            throw new ConflictException("IDEMPOTENCY_KEY_REUSED",
                    "Cette clé d'idempotence a déjà été utilisée avec une autre requête");
        }
        return toResponse(reservation);
    }

    private ReservationDtos.Response toResponse(Reservation reservation) {
        return new ReservationDtos.Response(reservation.getId(), reservation.getUserId(),
                reservation.getProjectionId(), reservation.getNombrePlaces(), reservation.getMontant(),
                reservation.getStatut(), reservation.getCodeQR(), reservation.getPaymentId());
    }
}
