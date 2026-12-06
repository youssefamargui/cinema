package fr.cineresa.films.repository;

import fr.cineresa.films.domain.SeatAllocation;
import fr.cineresa.films.domain.SeatAllocationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SeatAllocationRepository extends JpaRepository<SeatAllocation, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from SeatAllocation a where a.reservationId = :reservationId")
    Optional<SeatAllocation> findByReservationIdForUpdate(@Param("reservationId") Long reservationId);

    boolean existsByProjection_IdAndStatus(Long projectionId, SeatAllocationStatus status);
}
