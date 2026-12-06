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

import java.util.UUID;

@Entity
@Table(name = "seat_allocations")
public class SeatAllocation {
    @Id
    @Column(name = "operation_id", nullable = false, updatable = false)
    private UUID operationId;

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

    public SeatAllocation(UUID operationId, Projection projection, int nombrePlaces) {
        this.operationId = operationId;
        this.projection = projection;
        this.nombrePlaces = nombrePlaces;
        this.status = SeatAllocationStatus.RESERVED;
    }

    public void release() {
        this.status = SeatAllocationStatus.RELEASED;
    }

    public UUID getOperationId() {
        return operationId;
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
