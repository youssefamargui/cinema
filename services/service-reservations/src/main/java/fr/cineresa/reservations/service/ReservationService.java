package fr.cineresa.reservations.service;

import feign.FeignException;
import fr.cineresa.reservations.api.ReservationDtos;
import fr.cineresa.reservations.client.InventoryClient;
import fr.cineresa.reservations.client.PaymentClient;
import fr.cineresa.reservations.client.ProjectionClient;
import fr.cineresa.reservations.client.UserClient;
import fr.cineresa.reservations.domain.Reservation;
import fr.cineresa.reservations.domain.ReservationStatus;
import fr.cineresa.reservations.messaging.NotificationPublisher;
import fr.cineresa.reservations.repository.ReservationRepository;
import fr.cineresa.reservations.web.ConflictException;
import fr.cineresa.reservations.web.ForbiddenException;
import fr.cineresa.reservations.web.NotFoundException;
import fr.cineresa.reservations.web.ServiceUnavailableException;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class ReservationService {
    private final ReservationRepository reservationRepository;
    private final UserClient userClient;
    private final ProjectionClient projectionClient;
    private final InventoryClient inventoryClient;
    private final PaymentClient paymentClient;
    private final NotificationPublisher notificationPublisher;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    public ReservationService(ReservationRepository reservationRepository, UserClient userClient,
                              ProjectionClient projectionClient, InventoryClient inventoryClient,
                              PaymentClient paymentClient, NotificationPublisher notificationPublisher,
                              CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.reservationRepository = reservationRepository;
        this.userClient = userClient;
        this.projectionClient = projectionClient;
        this.inventoryClient = inventoryClient;
        this.paymentClient = paymentClient;
        this.notificationPublisher = notificationPublisher;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public ReservationDtos.Response create(ReservationDtos.CreateRequest request, String idempotencyKey) {
        Reservation replay = reservationRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (replay != null) {
            return replay(replay, request);
        }

        ReservationDtos.UserInfo user = getUser(request.userId());
        if (!user.actif()) {
            throw new ForbiddenException("USER_INACTIVE", "L'utilisateur est désactivé");
        }

        ProjectionClient.ProjectionResponse projection = getProjection(request.projectionId());
        if (!"PROGRAMMEE".equals(projection.statut()) || !projection.dateHeure().isAfter(LocalDateTime.now())) {
            throw new ConflictException("PROJECTION_CLOSED", "La séance n'est pas ouverte à la réservation");
        }
        BigDecimal amount = projection.tarifUnitaire().multiply(BigDecimal.valueOf(request.nombrePlaces()));
        UUID inventoryOperationId = UUID.randomUUID();

        Reservation reservation;
        try {
            reservation = reservationRepository.save(new Reservation(
                    request.userId(), user.email(), request.projectionId(),
                    request.nombrePlaces(), amount, inventoryOperationId, idempotencyKey));
        } catch (DataIntegrityViolationException ex) {
            Reservation concurrentReplay = reservationRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
            if (concurrentReplay != null) {
                return replay(concurrentReplay, request);
            }
            throw ex;
        } catch (DataAccessException ex) {
            throw new ServiceUnavailableException("Impossible d'enregistrer la clé d'idempotence de la réservation");
        }

        try {
            inventoryClient.reserve(request.projectionId(),
                    new ReservationDtos.InventoryReserveRequest(inventoryOperationId, request.nombrePlaces()));
        } catch (FeignException ex) {
            if (ex.status() == 409) {
                cancelBeforeAllocation(reservation);
                throw new ConflictException("SEATS_UNAVAILABLE",
                        "Places insuffisantes pour la projection " + request.projectionId());
            }
            if (ex.status() == 404) {
                cancelBeforeAllocation(reservation);
                throw new NotFoundException("PROJECTION_NOT_FOUND",
                        "Séance introuvable : " + request.projectionId());
            }
            releaseAfterUncertainReserve(request.projectionId(), inventoryOperationId);
            cancelBeforeAllocation(reservation);
            throw new ServiceUnavailableException("Impossible de réserver les places auprès de service-films");
        }

        if (amount.signum() == 0) {
            return confirmReservation(reservation, null);
        }

        ReservationDtos.PaymentResponse payment;
        try {
            payment = paymentClient.create("reservation-payment-" + reservation.getId(),
                    new ReservationDtos.PaymentCreateRequest(reservation.getId(), amount, "CARTE"));
        } catch (FeignException ex) {
            payment = recoverPayment(reservation);
            if (payment == null) {
                cancelReservation(reservation);
                throw new ServiceUnavailableException(
                        "Le résultat du paiement est inconnu ; la réservation a été annulée et compensée");
            }
        }

        if ("ECHOUE".equals(payment.statut())) {
            cancelReservation(reservation);
            throw new ConflictException("PAYMENT_DECLINED", "Le paiement a été refusé");
        }
        if (!"ENCAISSE".equals(payment.statut())) {
            cancelReservation(reservation);
            throw new ServiceUnavailableException("Le service de paiement a renvoyé un état inattendu");
        }

        return confirmReservation(reservation, payment.id());
    }

    private ReservationDtos.Response confirmReservation(Reservation reservation, Long paymentId) {
        String qrCode = "CR-" + reservation.getId() + "-" + UUID.randomUUID().toString().substring(0, 8);
        reservation.confirm(paymentId, qrCode);
        try {
            Reservation confirmed = reservationRepository.save(reservation);
            notificationPublisher.reservationConfirmed(confirmed);
            return toResponse(confirmed);
        } catch (DataAccessException ex) {
            cancelReservation(reservation);
            throw new ServiceUnavailableException(
                    "La réservation n'a pas pu être confirmée ; paiement et places compensés");
        }
    }

    public ReservationDtos.Response cancel(Long id) {
        Reservation reservation = requireReservation(id);
        if (reservation.getStatut() == ReservationStatus.REMBOURSEE) {
            return toResponse(reservation);
        }
        cancelReservation(reservation);
        return toResponse(requireReservation(id));
    }

    public ReservationDtos.Response updateStatus(Long id, ReservationDtos.StatusRequest request) {
        if (request.statut() == ReservationStatus.ANNULEE) {
            return cancel(id);
        }
        Reservation reservation = requireReservation(id);
        if (reservation.getStatut() == request.statut()) {
            return toResponse(reservation);
        }
        throw new ConflictException("STATUS_MANAGED_BY_ORCHESTRATOR",
                "Seule l'annulation peut être demandée directement ; confirmation et remboursement sont orchestrés");
    }

    public ReservationDtos.Response findById(Long id) {
        return toResponse(requireReservation(id));
    }

    public List<ReservationDtos.Response> findAll(Long userId) {
        List<Reservation> reservations = userId == null
                ? reservationRepository.findAll()
                : reservationRepository.findAllByUserIdOrderById(userId);
        return reservations.stream().map(this::toResponse).toList();
    }

    public ReservationDtos.DetailsResponse findDetails(Long id) {
        Reservation reservation = requireReservation(id);
        ReservationDtos.UserInfo user = getUser(reservation.getUserId());
        ProjectionClient.ProjectionResponse projection = getProjection(reservation.getProjectionId());
        ReservationDtos.MovieInfo movie;
        try {
            movie = projectionClient.getMovie(projection.filmId());
        } catch (FeignException.NotFound ex) {
            throw new NotFoundException("MOVIE_NOT_FOUND", "Film introuvable : " + projection.filmId());
        } catch (FeignException ex) {
            throw new ServiceUnavailableException("Impossible de récupérer le film pour la réservation");
        }

        ReservationDtos.PaymentInfo payment = null;
        try {
            ReservationDtos.PaymentResponse result = paymentClient.findByReservationId(id);
            payment = new ReservationDtos.PaymentInfo(result.id(), result.statut(), result.moyen(), result.montant());
        } catch (FeignException.NotFound ignored) {
            // Une réservation annulée avant l'encaissement peut ne pas avoir de paiement.
        } catch (FeignException ex) {
            throw new ServiceUnavailableException("Impossible de récupérer le paiement de la réservation");
        }

        ReservationDtos.ProjectionInfo projectionInfo = new ReservationDtos.ProjectionInfo(
                projection.id(), projection.nomSalle(), projection.dateHeure(), projection.tarifUnitaire(),
                projection.placesTotales(), projection.placesRestantes(), projection.statut(), movie);
        return new ReservationDtos.DetailsResponse(reservation.getId(), reservation.getStatut(),
                reservation.getNombrePlaces(), reservation.getMontant(), reservation.getCodeQR(),
                user, projectionInfo, payment);
    }

    private ReservationDtos.UserInfo getUser(Long id) {
        try {
            return callWithCircuitBreaker("user-service", () -> userClient.getUser(id),
                    "Impossible de vérifier l'utilisateur auprès de service-utilisateurs");
        } catch (FeignException.NotFound ex) {
            throw new NotFoundException("USER_NOT_FOUND", "Utilisateur introuvable : " + id);
        } catch (FeignException ex) {
            throw new ServiceUnavailableException("Impossible de vérifier l'utilisateur auprès de service-utilisateurs");
        }
    }

    private ProjectionClient.ProjectionResponse getProjection(Long id) {
        try {
            return callWithCircuitBreaker("projection-service", () -> projectionClient.getProjection(id),
                    "Impossible de récupérer la séance auprès de service-films");
        } catch (FeignException.NotFound ex) {
            throw new NotFoundException("PROJECTION_NOT_FOUND", "Séance introuvable : " + id);
        } catch (FeignException ex) {
            throw new ServiceUnavailableException("Impossible de récupérer la séance auprès de service-films");
        }
    }

    private <T> T callWithCircuitBreaker(String id, Supplier<T> call, String unavailableMessage) {
        return circuitBreakerFactory.create(id).run(call, failure -> {
            if (failure instanceof FeignException.NotFound notFound) {
                throw notFound;
            }
            throw new ServiceUnavailableException(unavailableMessage);
        });
    }

    private ReservationDtos.PaymentResponse recoverPayment(Reservation reservation) {
        try {
            return paymentClient.findByReservationId(reservation.getId());
        } catch (FeignException.NotFound ex) {
            return null;
        } catch (FeignException ex) {
            throw new ServiceUnavailableException(
                    "Le résultat du paiement est inconnu ; la réservation reste en attente pour éviter une annulation sans remboursement");
        }
    }

    private void cancelReservation(Reservation reservation) {
        if (reservation.getUserEmail() == null || reservation.getUserEmail().isBlank()) {
            ReservationDtos.UserInfo user = getUser(reservation.getUserId());
            reservation.recordUserEmail(user.email());
            reservationRepository.save(reservation);
        }
        boolean newlyCancelled = reservation.getStatut() != ReservationStatus.ANNULEE
                && reservation.getStatut() != ReservationStatus.REMBOURSEE;
        reservation.cancel();
        reservationRepository.save(reservation);
        if (newlyCancelled) {
            notificationPublisher.reservationCancelled(reservation);
        }

        if (!reservation.isPlacesLiberees()) {
            try {
                inventoryClient.release(reservation.getProjectionId(),
                        new ReservationDtos.InventoryReleaseRequest(reservation.getInventoryOperationId()));
                reservation.markSeatsReleased();
                reservationRepository.save(reservation);
            } catch (FeignException ex) {
                throw new ServiceUnavailableException(
                        "La réservation est annulée mais les places n'ont pas pu être libérées");
            }
        }

        ReservationDtos.PaymentResponse payment;
        try {
            payment = paymentClient.findByReservationId(reservation.getId());
        } catch (FeignException.NotFound ex) {
            return;
        } catch (FeignException ex) {
            throw new ServiceUnavailableException(
                    "Les places sont libérées, mais le statut du paiement n'a pas pu être vérifié");
        }

        if ("ENCAISSE".equals(payment.statut())) {
            try {
                payment = paymentClient.refund(payment.id());
            } catch (FeignException ex) {
                throw new ServiceUnavailableException(
                        "Les places sont libérées, mais le paiement n'a pas pu être remboursé");
            }
        }
        if ("REMBOURSE".equals(payment.statut())) {
            reservation.markRefunded();
            reservationRepository.save(reservation);
            notificationPublisher.paymentRefunded(reservation);
        }
    }

    private void releaseAfterUncertainReserve(Long projectionId, UUID operationId) {
        try {
            inventoryClient.release(projectionId, new ReservationDtos.InventoryReleaseRequest(operationId));
        } catch (FeignException ex) {
            throw new ServiceUnavailableException(
                    "Le résultat de la réservation des places est inconnu et la compensation a échoué");
        }
    }

    private void cancelBeforeAllocation(Reservation reservation) {
        reservation.cancel();
        reservation.markSeatsReleased();
        reservationRepository.save(reservation);
    }

    private Reservation requireReservation(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("RESERVATION_NOT_FOUND", "Réservation introuvable : " + id));
    }

    private ReservationDtos.Response toResponse(Reservation reservation) {
        return new ReservationDtos.Response(reservation.getId(), reservation.getUserId(),
                reservation.getProjectionId(), reservation.getNombrePlaces(), reservation.getMontant(),
                reservation.getStatut(), reservation.getCodeQR(), reservation.getPaymentId());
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
}
