package fr.cineresa.films.service;

import fr.cineresa.films.domain.CancelledReservation;
import fr.cineresa.films.domain.Projection;
import fr.cineresa.films.domain.ProjectionStatus;
import fr.cineresa.films.domain.SeatAllocation;
import fr.cineresa.films.domain.SeatAllocationStatus;
import fr.cineresa.films.repository.CancelledReservationRepository;
import fr.cineresa.films.repository.ProjectionRepository;
import fr.cineresa.films.repository.SeatAllocationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class ProjectionInventoryService {
    private final ProjectionRepository projectionRepository;
    private final SeatAllocationRepository allocationRepository;
    private final CancelledReservationRepository cancelledReservationRepository;

    public ProjectionInventoryService(ProjectionRepository projectionRepository,
                                      SeatAllocationRepository allocationRepository,
                                      CancelledReservationRepository cancelledReservationRepository) {
        this.projectionRepository = projectionRepository;
        this.allocationRepository = allocationRepository;
        this.cancelledReservationRepository = cancelledReservationRepository;
    }

    @Transactional
    public boolean reserve(Long reservationId, Long projectionId, int nombrePlaces) {
        if (cancelledReservationRepository.existsById(reservationId)) {
            return false;
        }

        SeatAllocation allocation = allocationRepository.findById(reservationId).orElse(null);
        if (allocation != null) {
            return allocation.getProjection().getId().equals(projectionId)
                    && allocation.getNombrePlaces() == nombrePlaces
                    && allocation.getStatus() == SeatAllocationStatus.RESERVED;
        }

        int updated = projectionRepository.reservePlaces(
                projectionId, nombrePlaces, ProjectionStatus.PROGRAMMEE, LocalDateTime.now());
        if (updated == 0) {
            return false;
        }

        Projection projection = projectionRepository.findById(projectionId)
                .orElseThrow(() -> new IllegalStateException("Reserved projection disappeared: " + projectionId));
        allocationRepository.save(new SeatAllocation(reservationId, projection, nombrePlaces));
        return true;
    }

    @Transactional
    public void release(Long reservationId) {
        cancelledReservationRepository.findById(reservationId)
                .orElseGet(() -> cancelledReservationRepository.save(new CancelledReservation(reservationId)));

        allocationRepository.findByReservationIdForUpdate(reservationId).ifPresent(allocation -> {
            if (allocation.getStatus() == SeatAllocationStatus.RESERVED) {
                int updated = projectionRepository.releasePlaces(
                        allocation.getProjection().getId(), allocation.getNombrePlaces());
                if (updated == 0) {
                    throw new IllegalStateException("Could not release seats for reservation " + reservationId);
                }
                allocation.release();
                allocationRepository.save(allocation);
            }
        });
    }
}
