package fr.cineresa.paiements.repository;

import fr.cineresa.paiements.domain.CancelledPaymentReservation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CancelledPaymentReservationRepository
        extends JpaRepository<CancelledPaymentReservation, Long> {
}
