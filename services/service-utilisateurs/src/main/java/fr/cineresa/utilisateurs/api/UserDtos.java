package fr.cineresa.utilisateurs.api;

import fr.cineresa.utilisateurs.domain.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class UserDtos {
    private UserDtos() {
    }

    public record Request(
            @NotBlank @Size(max = 120) String nom,
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull UserRole role
    ) {
    }

    public record Response(Long id, String nom, String email, UserRole role, boolean actif) {
    }
}
