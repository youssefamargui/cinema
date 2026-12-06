package fr.cineresa.reservations.repository;

import fr.cineresa.reservations.domain.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    List<Reservation> findAllByUserIdOrderById(Long userId);

    java.util.Optional<Reservation> findByIdempotencyKey(String idempotencyKey);

    List<Reservation> findAllByProjectionIdOrderById(Long projectionId);
}
