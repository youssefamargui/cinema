package fr.cineresa.reservations.api;

import fr.cineresa.reservations.domain.ReservationStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public final class ReservationDtos {
    private ReservationDtos() {
    }

    public record CreateRequest(
            @NotNull @Min(1) Long userId,
            @NotNull @Min(1) Long projectionId,
            @Min(1) int nombrePlaces
    ) {
    }

    public record Response(
            Long id,
            Long userId,
            Long projectionId,
            int nombrePlaces,
            BigDecimal montant,
            ReservationStatus statut,
            String codeQR,
            Long paymentId
    ) {
    }

    public record UserInfo(Long id, String nom, String email, String role, boolean actif) {
    }

    public record ProjectionInfo(
            Long id,
            Long filmId,
            java.time.LocalDateTime dateHeure,
            BigDecimal tarifUnitaire,
            String statut,
            int placesRestantes
    ) {
    }
}
