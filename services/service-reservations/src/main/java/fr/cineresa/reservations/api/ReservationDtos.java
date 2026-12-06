package fr.cineresa.reservations.api;

import fr.cineresa.reservations.domain.ReservationStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public final class ReservationDtos {
    private ReservationDtos() {
    }

    public record CreateRequest(
            @NotNull @Min(1) Long userId,
            @NotNull @Min(1) Long projectionId,
            @Min(1) int nombrePlaces
    ) {
    }

    public record StatusRequest(@NotNull ReservationStatus statut) {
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

    public record MovieInfo(Long id, String titre, int dureeMinutes, String genre, int ageMinimum) {
    }

    public record ProjectionInfo(
            Long id,
            String nomSalle,
            LocalDateTime dateHeure,
            BigDecimal tarifUnitaire,
            int placesTotales,
            int placesRestantes,
            String statut,
            MovieInfo film
    ) {
    }

    public record PaymentInfo(Long id, String statut, String moyen, BigDecimal montant) {
    }

    public record DetailsResponse(
            Long id,
            ReservationStatus statut,
            int nombrePlaces,
            BigDecimal montant,
            String codeQR,
            UserInfo utilisateur,
            ProjectionInfo projection,
            PaymentInfo paiement
    ) {
    }

    public record InventoryReserveRequest(@NotNull UUID operationId, @Min(1) int nombrePlaces) {
    }

    public record InventoryReleaseRequest(@NotNull UUID operationId) {
    }

    public record InventoryResponse(UUID operationId, Long projectionId, int nombrePlaces,
                                    String status, int placesRestantes) {
    }

    public record PaymentCreateRequest(Long reservationId, BigDecimal montant, String moyen) {
    }

    public record PaymentResponse(Long id, Long reservationId, BigDecimal montant,
                                  String moyen, String statut) {
    }
}
