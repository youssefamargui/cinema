package fr.cineresa.films.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "seat_allocations")
public class SeatAllocation {
    @Id
    @Column(nullable = false, updatable = false)
    private Long reservationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "projection_id", nullable = false)
    private Projection projection;

    @Column(nullable = false)
    private int nombrePlaces;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SeatAllocationStatus status;

    protected SeatAllocation() {
    }

    public SeatAllocation(Long reservationId, Projection projection, int nombrePlaces) {
        this.reservationId = reservationId;
        this.projection = projection;
        this.nombrePlaces = nombrePlaces;
        this.status = SeatAllocationStatus.RESERVED;
    }

    public void release() {
        status = SeatAllocationStatus.RELEASED;
    }

    public Long getReservationId() {
        return reservationId;
    }

    public Projection getProjection() {
        return projection;
    }

    public int getNombrePlaces() {
        return nombrePlaces;
    }

    public SeatAllocationStatus getStatus() {
        return status;
    }
}
