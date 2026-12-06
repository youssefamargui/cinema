package fr.cineresa.films.service;

import fr.cineresa.films.api.SeatOperationDtos;
import fr.cineresa.films.domain.Projection;
import fr.cineresa.films.domain.ProjectionStatus;
import fr.cineresa.films.domain.SeatAllocation;
import fr.cineresa.films.domain.SeatAllocationStatus;
import fr.cineresa.films.repository.ProjectionRepository;
import fr.cineresa.films.repository.SeatAllocationRepository;
import fr.cineresa.films.web.ConflictException;
import fr.cineresa.films.web.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.time.LocalDateTime;

@Service
public class ProjectionInventoryService {
    private final ProjectionRepository projectionRepository;
    private final SeatAllocationRepository allocationRepository;

    public ProjectionInventoryService(ProjectionRepository projectionRepository,
                                      SeatAllocationRepository allocationRepository) {
        this.projectionRepository = projectionRepository;
        this.allocationRepository = allocationRepository;
    }

    @Transactional
    public SeatOperationDtos.Response reserve(Long projectionId, SeatOperationDtos.ReserveRequest request) {
        Optional<SeatAllocation> existing = allocationRepository.findById(request.operationId());
        if (existing.isPresent()) {
            SeatAllocation allocation = existing.get();
            if (!allocation.getProjection().getId().equals(projectionId)
                    || allocation.getNombrePlaces() != request.nombrePlaces()) {
                throw new ConflictException("INVENTORY_OPERATION_MISMATCH",
                        "Cette clé d'opération a déjà été utilisée avec d'autres paramètres");
            }
            if (allocation.getStatus() == SeatAllocationStatus.RELEASED) {
                throw new ConflictException("INVENTORY_OPERATION_RELEASED",
                        "Cette opération de réservation a déjà été libérée");
            }
            return toResponse(allocation);
        }

        int updated = projectionRepository.reservePlaces(
                projectionId, request.nombrePlaces(), ProjectionStatus.PROGRAMMEE, LocalDateTime.now());
        if (updated == 0) {
            if (!projectionRepository.existsById(projectionId)) {
                throw new NotFoundException("PROJECTION_NOT_FOUND", "Séance introuvable : " + projectionId);
            }
            throw new ConflictException("SEATS_UNAVAILABLE",
                    "Séance passée, annulée ou nombre de places insuffisant pour la projection " + projectionId);
        }

        Projection projection = projectionRepository.findById(projectionId)
                .orElseThrow(() -> new NotFoundException("PROJECTION_NOT_FOUND", "Séance introuvable : " + projectionId));
        SeatAllocation allocation = allocationRepository.save(
                new SeatAllocation(request.operationId(), projection, request.nombrePlaces()));
        return toResponse(allocation);
    }

    @Transactional
    public SeatOperationDtos.Response release(Long projectionId, SeatOperationDtos.ReleaseRequest request) {
        Optional<SeatAllocation> found = allocationRepository.findByOperationIdForUpdate(request.operationId());
        if (found.isEmpty()) {
            throw new NotFoundException("SEAT_ALLOCATION_NOT_FOUND",
                    "Opération de réservation introuvable : " + request.operationId());
        }

        SeatAllocation allocation = found.get();
        if (!allocation.getProjection().getId().equals(projectionId)) {
            throw new ConflictException("INVENTORY_OPERATION_MISMATCH",
                    "L'opération de réservation ne correspond pas à cette séance");
        }
        if (allocation.getStatus() == SeatAllocationStatus.RELEASED) {
            return toResponse(allocation);
        }

        int updated = projectionRepository.releasePlaces(projectionId, allocation.getNombrePlaces());
        if (updated == 0) {
            throw new ConflictException("SEAT_RELEASE_CONFLICT",
                    "La libération dépasserait le stock total de la séance");
        }

        allocation.release();
        SeatAllocation released = allocationRepository.save(allocation);
        Projection projection = projectionRepository.findById(projectionId)
                .orElseThrow(() -> new NotFoundException("PROJECTION_NOT_FOUND", "Séance introuvable : " + projectionId));
        return toResponse(released, projection);
    }

    private SeatOperationDtos.Response toResponse(SeatAllocation allocation) {
        return toResponse(allocation, allocation.getProjection());
    }

    private SeatOperationDtos.Response toResponse(SeatAllocation allocation, Projection projection) {
        return new SeatOperationDtos.Response(allocation.getOperationId(), projection.getId(),
                allocation.getNombrePlaces(), allocation.getStatus(), projection.getPlacesRestantes());
    }
}
