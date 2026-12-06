package fr.cineresa.films.repository;

import fr.cineresa.films.domain.CancelledReservation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CancelledReservationRepository extends JpaRepository<CancelledReservation, Long> {
}
