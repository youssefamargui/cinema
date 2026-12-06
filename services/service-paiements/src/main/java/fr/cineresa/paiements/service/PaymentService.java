package fr.cineresa.paiements.service;

import feign.FeignException;
import fr.cineresa.paiements.api.PaymentDtos;
import fr.cineresa.paiements.domain.Payment;
import fr.cineresa.paiements.domain.PaymentStatus;
import fr.cineresa.paiements.repository.PaymentRepository;
import fr.cineresa.paiements.client.ReservationClient;
import fr.cineresa.paiements.web.ConflictException;
import fr.cineresa.paiements.web.NotFoundException;
import fr.cineresa.paiements.web.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PaymentService {
    private final PaymentRepository paymentRepository;
    private final ReservationClient reservationClient;
    private final boolean forceDecline;

    public PaymentService(PaymentRepository paymentRepository, ReservationClient reservationClient,
                          @Value("${cineresa.payment.force-decline:false}") boolean forceDecline) {
        this.paymentRepository = paymentRepository;
        this.reservationClient = reservationClient;
        this.forceDecline = forceDecline;
    }

    public PaymentDtos.Response create(PaymentDtos.CreateRequest request, String idempotencyKey) {
        Payment existing = paymentRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing != null) {
            return replay(existing, request);
        }

        PaymentDtos.ReservationResponse reservation;
        try {
            reservation = reservationClient.getReservation(request.reservationId());
        } catch (FeignException.NotFound ex) {
            throw new NotFoundException("RESERVATION_NOT_FOUND",
                    "Réservation introuvable : " + request.reservationId());
        } catch (FeignException ex) {
            throw new ServiceUnavailableException("Impossible de vérifier la réservation auprès de service-reservations");
        }

        if (!"EN_ATTENTE_PAIEMENT".equals(reservation.statut())) {
            throw new ConflictException("RESERVATION_NOT_PAYABLE",
                    "La réservation n'est pas en attente de paiement");
        }
        if (reservation.montant() == null || reservation.montant().compareTo(request.montant()) != 0) {
            throw new ConflictException("PAYMENT_AMOUNT_MISMATCH",
                    "Le montant transmis ne correspond pas au montant calculé pour la réservation");
        }
        if (paymentRepository.existsByReservationId(request.reservationId())) {
            throw new ConflictException("PAYMENT_ALREADY_EXISTS",
                    "Un paiement existe déjà pour cette réservation");
        }

        PaymentStatus status = forceDecline ? PaymentStatus.ECHOUE : PaymentStatus.ENCAISSE;
        try {
            Payment payment = paymentRepository.save(new Payment(
                    request.reservationId(), idempotencyKey, reservation.montant(), request.moyen(), status));
            return toResponse(payment);
        } catch (DataIntegrityViolationException ex) {
            Payment concurrentReplay = paymentRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
            if (concurrentReplay != null) {
                return replay(concurrentReplay, request);
            }
            throw new ConflictException("PAYMENT_ALREADY_EXISTS",
                    "Un paiement existe déjà pour cette réservation");
        }
    }

    @Transactional(readOnly = true)
    public PaymentDtos.Response findById(Long id) {
        return paymentRepository.findById(id).map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("PAYMENT_NOT_FOUND", "Paiement introuvable : " + id));
    }

    @Transactional(readOnly = true)
    public PaymentDtos.Response findByReservationId(Long reservationId) {
        return paymentRepository.findByReservationId(reservationId).map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("PAYMENT_NOT_FOUND",
                        "Aucun paiement pour la réservation " + reservationId));
    }

    @Transactional(readOnly = true)
    public List<PaymentDtos.Response> findAll() {
        return paymentRepository.findAll(Sort.by("id")).stream().map(this::toResponse).toList();
    }

    @Transactional
    public PaymentDtos.Response refund(Long id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("PAYMENT_NOT_FOUND", "Paiement introuvable : " + id));
        if (payment.getStatut() != PaymentStatus.ENCAISSE) {
            throw new ConflictException("PAYMENT_NOT_REFUNDABLE",
                    "Seul un paiement encaissé peut être remboursé");
        }
        payment.refund();
        return toResponse(payment);
    }

    private PaymentDtos.Response toResponse(Payment payment) {
        return new PaymentDtos.Response(payment.getId(), payment.getReservationId(),
                payment.getMontant(), payment.getMoyen(), payment.getStatut());
    }

    private PaymentDtos.Response replay(Payment payment, PaymentDtos.CreateRequest request) {
        if (!payment.getReservationId().equals(request.reservationId())
                || payment.getMontant().compareTo(request.montant()) != 0
                || payment.getMoyen() != request.moyen()) {
            throw new ConflictException("IDEMPOTENCY_KEY_REUSED",
                    "Cette clé d'idempotence a déjà été utilisée avec une autre requête");
        }
        return toResponse(payment);
    }
}
