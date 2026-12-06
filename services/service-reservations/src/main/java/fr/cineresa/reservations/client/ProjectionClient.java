package fr.cineresa.reservations.client;

import fr.cineresa.reservations.api.ReservationDtos;
import fr.cineresa.feignconfig.ReadOnlyFeignConfiguration;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "service-films", contextId = "projectionClient",
        configuration = ReadOnlyFeignConfiguration.class)
public interface ProjectionClient {
    @GetMapping("/projections/{id}")
    ProjectionResponse getProjection(@PathVariable("id") Long id);

    record ProjectionResponse(Long id, Long filmId, String nomSalle, java.time.LocalDateTime dateHeure,
                               java.math.BigDecimal tarifUnitaire, int placesTotales,
                               int placesRestantes, String statut) {
    }

    @GetMapping("/movies/{id}")
    ReservationDtos.MovieInfo getMovie(@PathVariable("id") Long id);
}
