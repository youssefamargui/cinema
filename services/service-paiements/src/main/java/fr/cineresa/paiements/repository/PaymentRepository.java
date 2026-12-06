package fr.cineresa.paiements.repository;

import fr.cineresa.paiements.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByReservationId(Long reservationId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    boolean existsByReservationId(Long reservationId);
}
