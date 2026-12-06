package fr.cineresa.films.api;

import fr.cineresa.films.domain.SeatAllocationStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public final class SeatOperationDtos {
    private SeatOperationDtos() {
    }

    public record ReserveRequest(@NotNull UUID operationId, @Min(1) int nombrePlaces) {
    }

    public record ReleaseRequest(@NotNull UUID operationId) {
    }

    public record Response(UUID operationId, Long projectionId, int nombrePlaces,
                           SeatAllocationStatus status, int placesRestantes) {
    }
}
