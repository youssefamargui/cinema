package fr.cineresa.paiements.service;

import fr.cineresa.paiements.api.PaymentDtos;
import fr.cineresa.paiements.domain.Payment;
import fr.cineresa.paiements.repository.PaymentRepository;
import fr.cineresa.paiements.web.NotFoundException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PaymentService {
    private final PaymentRepository paymentRepository;

    public PaymentService(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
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

    private PaymentDtos.Response toResponse(Payment payment) {
        return new PaymentDtos.Response(payment.getId(), payment.getReservationId(),
                payment.getMontant(), payment.getMoyen(), payment.getStatut());
    }
}
