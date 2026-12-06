package fr.cineresa.reservations.repository;

import fr.cineresa.reservations.domain.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    List<Reservation> findAllByUserIdOrderById(Long userId);

    Optional<Reservation> findByIdempotencyKey(String idempotencyKey);
}
