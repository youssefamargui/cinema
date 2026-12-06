package fr.cineresa.paiements.api;

import fr.cineresa.paiements.domain.PaymentMethod;
import fr.cineresa.paiements.domain.PaymentStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public final class PaymentDtos {
    private PaymentDtos() {
    }

    public record CreateRequest(
            @NotNull @Min(1) Long reservationId,
            @NotNull @DecimalMin(value = "0.01") BigDecimal montant,
            @NotNull PaymentMethod moyen
    ) {
    }

    public record Response(Long id, Long reservationId, BigDecimal montant,
                           PaymentMethod moyen, PaymentStatus statut) {
    }

    public record ReservationResponse(Long id, BigDecimal montant, String statut) {
    }
}
