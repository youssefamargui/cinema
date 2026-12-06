package fr.cineresa.paiements.client;

import fr.cineresa.paiements.api.PaymentDtos;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "service-reservations")
public interface ReservationClient {
    @GetMapping("/reservations/{id}")
    PaymentDtos.ReservationResponse getReservation(@PathVariable("id") Long id);
}
