package fr.cineresa.films.api;

import fr.cineresa.films.domain.ProjectionStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class ProjectionDtos {
    private ProjectionDtos() {
    }

    public record Request(
            @NotNull @Min(1) Long filmId,
            @NotBlank @Size(max = 100) String nomSalle,
            @NotNull @Future LocalDateTime dateHeure,
            @NotNull @DecimalMin("0.00") BigDecimal tarifUnitaire,
            @Min(1) int placesTotales
    ) {
    }

    public record Response(
            Long id,
            Long filmId,
            String nomSalle,
            LocalDateTime dateHeure,
            BigDecimal tarifUnitaire,
            int placesTotales,
            int placesRestantes,
            ProjectionStatus statut
    ) {
    }
}
