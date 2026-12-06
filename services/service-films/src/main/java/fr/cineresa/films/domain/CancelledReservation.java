package fr.cineresa.films.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "cancelled_reservations")
public class CancelledReservation {
    @Id
    private Long reservationId;

    @Column(nullable = false, updatable = false)
    private Instant cancelledAt;

    protected CancelledReservation() {
    }

    public CancelledReservation(Long reservationId) {
        this.reservationId = reservationId;
        this.cancelledAt = Instant.now();
    }
}
