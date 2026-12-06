package fr.cineresa.paiements.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "cancelled_payment_reservations")
public class CancelledPaymentReservation {
    @Id
    private Long reservationId;

    @Column(nullable = false, updatable = false)
    private Instant cancelledAt;

    protected CancelledPaymentReservation() {
    }

    public CancelledPaymentReservation(Long reservationId) {
        this.reservationId = reservationId;
        this.cancelledAt = Instant.now();
    }
}
