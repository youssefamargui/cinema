package fr.cineresa.films.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class MovieDtos {
    private MovieDtos() {
    }

    public record Request(
            @NotBlank @Size(max = 150) String titre,
            @Min(1) int dureeMinutes,
            @NotBlank @Size(max = 80) String genre,
            @Min(0) @Max(120) int ageMinimum
    ) {
    }

    public record Response(Long id, String titre, int dureeMinutes, String genre, int ageMinimum) {
    }
}
